package tr.com.yavuzduran.inquiry;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.common.BadRequestException;
import tr.com.yavuzduran.common.NotFoundException;
import tr.com.yavuzduran.customer.Customer;
import tr.com.yavuzduran.customer.CustomerDeleting;
import tr.com.yavuzduran.customer.CustomerReassigned;
import tr.com.yavuzduran.customer.CustomerService;
import tr.com.yavuzduran.inquiry.dto.InquiryRequest;
import tr.com.yavuzduran.inquiry.dto.InquiryResponse;
import tr.com.yavuzduran.location.LocationService;
import tr.com.yavuzduran.user.User;
import tr.com.yavuzduran.user.UserService;
import tr.com.yavuzduran.voice.SubjectType;
import tr.com.yavuzduran.voice.SubjectVoiceNoteService;

/**
 * Inquiries (#9). An inquiry belongs to a customer and is seen like the customer: by its agent and the office
 * admin (ADR-0006). Its owner follows the customer when the admin reassigns it.
 */
@Service
public class InquiryService {

	private final InquiryRepository inquiries;

	private final CustomerService customers;

	private final LocationService locations;

	private final UserService users;

	private final SubjectVoiceNoteService voiceNotes;

	private final ApplicationEventPublisher events;

	InquiryService(InquiryRepository inquiries, CustomerService customers, LocationService locations,
			UserService users, SubjectVoiceNoteService voiceNotes, ApplicationEventPublisher events) {
		this.events = events;
		this.inquiries = inquiries;
		this.customers = customers;
		this.locations = locations;
		this.users = users;
		this.voiceNotes = voiceNotes;
	}

	/** @param customerId only this customer's inquiries; null for all the caller may see */
	@Transactional(readOnly = true)
	public List<InquiryResponse> list(CurrentUser user, UUID customerId, InquiryStatus status) {
		List<Inquiry> found;
		if (customerId != null) {
			customers.get(user, customerId);
			found = inquiries.findByCustomerIdOrderByCreatedAtDesc(customerId);
		}
		else {
			found = user.isOfficeAdmin() ? inquiries.findAllByOrderByUpdatedAtDesc()
					: inquiries.findByOwnerUserIdOrderByUpdatedAtDesc(user.userId());
		}
		return responses(found.stream().filter(i -> status == null || i.getStatus() == status).toList());
	}

	@Transactional(readOnly = true)
	public InquiryResponse getResponse(CurrentUser user, UUID id) {
		return responses(List.of(visible(user, id))).getFirst();
	}

	/** For other features (matching): the inquiry if the caller may see it, otherwise 404. */
	@Transactional(readOnly = true)
	public Inquiry get(CurrentUser user, UUID id) {
		return visible(user, id);
	}

	/** For matching (#11): every open inquiry of the office (system use, no visibility filter). */
	@Transactional(readOnly = true)
	public List<Inquiry> allOpen() {
		return inquiries.findByStatus(InquiryStatus.OPEN);
	}

	/** For matching (#11): any inquiry of the office by id (system use, no visibility filter). */
	@Transactional(readOnly = true)
	public java.util.Optional<Inquiry> find(UUID id) {
		return inquiries.findById(id);
	}

	/** For matching (#11): inquiries by id the caller may see. */
	@Transactional(readOnly = true)
	public List<Inquiry> visibleByIds(CurrentUser user, Collection<UUID> ids) {
		return inquiries.findAllById(ids).stream().filter(i -> canSee(user, i)).toList();
	}

	@Transactional
	public InquiryResponse create(CurrentUser user, InquiryRequest request) {
		Customer customer = customers.get(user, request.customerId());
		var inquiry = new Inquiry(customer.getId(), customer.getOwnerUserId());
		apply(inquiry, request);
		inquiries.saveAndFlush(inquiry);
		events.publishEvent(new InquirySaved(inquiry.getId()));
		return responses(List.of(inquiry)).getFirst();
	}

	@Transactional
	public InquiryResponse update(CurrentUser user, UUID id, InquiryRequest request) {
		var inquiry = visible(user, id);
		if (!inquiry.getCustomerId().equals(request.customerId())) {
			throw new BadRequestException("Talebin müşterisi değiştirilemez");
		}
		apply(inquiry, request);
		inquiries.flush();
		events.publishEvent(new InquirySaved(inquiry.getId()));
		return responses(List.of(inquiry)).getFirst();
	}

	@Transactional
	public InquiryResponse updateDescription(CurrentUser user, UUID id, String description) {
		var inquiry = visible(user, id);
		inquiry.replaceDescription(description);
		return responses(List.of(inquiry)).getFirst();
	}

	@Transactional
	public void delete(CurrentUser user, UUID id) {
		var inquiry = inquiries.findLockedById(id)
			.filter(i -> canSee(user, i))
			.orElseThrow(() -> new NotFoundException("Talep bulunamadı"));
		voiceNotes.deleteFor(SubjectType.INQUIRY, id);
		inquiries.delete(inquiry);
	}

	@Transactional
	public void lockVisible(CurrentUser user, UUID id) {
		inquiries.findLockedById(id)
			.filter(i -> canSee(user, i))
			.orElseThrow(() -> new NotFoundException("Talep bulunamadı"));
	}

	@Transactional
	public void appendBlock(UUID id, String block) {
		inquiries.findById(id).ifPresent(i -> i.appendBlock(block));
	}

	@EventListener
	void onCustomerReassigned(CustomerReassigned event) {
		inquiries.findByCustomerIdOrderByCreatedAtDesc(event.customerId()).forEach(i -> i.assignTo(event.toUserId()));
	}

	/** Inquiries of a merged duplicate move to the kept customer and its agent (#12). */
	@EventListener
	void onCustomerMerging(tr.com.yavuzduran.customer.CustomerMerging event) {
		inquiries.findLockedByCustomerId(event.fromCustomerId())
			.forEach(i -> i.moveToCustomer(event.intoCustomerId(), event.intoOwnerUserId()));
	}

	/**
	 * The rows go with the customer (FK cascade); their recordings must go too. Locked, so an upload in flight
	 * finishes first and its note is seen here.
	 */
	@EventListener
	void onCustomerDeleting(CustomerDeleting event) {
		inquiries.findLockedByCustomerId(event.customerId())
			.forEach(i -> voiceNotes.deleteFor(SubjectType.INQUIRY, i.getId()));
	}

	private Inquiry visible(CurrentUser user, UUID id) {
		return inquiries.findById(id)
			.filter(i -> canSee(user, i))
			.orElseThrow(() -> new NotFoundException("Talep bulunamadı"));
	}

	private static boolean canSee(CurrentUser user, Inquiry i) {
		return user.isOfficeAdmin() || i.getOwnerUserId().equals(user.userId());
	}

	private void apply(Inquiry inquiry, InquiryRequest r) {
		var districts = distinct(r.districtIds());
		var hoods = distinct(r.neighbourhoodIds());
		locations.validate(r.provinceId(), districts, hoods);
		if (r.areaMin() != null && r.areaMax() != null && r.areaMin() > r.areaMax()) {
			throw new BadRequestException("En küçük alan en büyük alandan büyük olamaz");
		}
		if (r.budgetMin() != null && r.budgetMax() != null && r.budgetMin().compareTo(r.budgetMax()) > 0) {
			throw new BadRequestException("En düşük bütçe en yüksek bütçeden büyük olamaz");
		}
		var rooms = r.roomTypes() == null ? List.<String>of()
				: distinct(r.roomTypes().stream().map(t -> t.replaceAll("\\s+", "")).toList());
		String note = r.urgencyNote() == null || r.urgencyNote().isBlank() ? null : r.urgencyNote().trim();
		inquiry.update(r.dealType(), r.propertyType(), r.provinceId(), districts, hoods, r.areaMin(), r.areaMax(),
				rooms, r.budgetMin(), r.budgetMax(), r.mortgage(), r.tradeIn(), note, r.status());
		inquiry.changeVisibility(r.visibility());
	}

	private static <T> List<T> distinct(Collection<T> values) {
		return values == null ? List.of() : new ArrayList<>(new LinkedHashSet<>(values));
	}

	private List<InquiryResponse> responses(List<Inquiry> found) {
		if (found.isEmpty()) {
			return List.of();
		}
		Map<UUID, String> userNames = users.list().stream().collect(Collectors.toMap(User::getId, User::getFullName));
		Map<UUID, String> customerNames = customers.namesOf(found.stream().map(Inquiry::getCustomerId).toList());
		Map<UUID, String> hoods = locations.neighbourhoodNames(
				found.stream().flatMap(i -> i.getNeighbourhoodIds().stream()).toList());
		return found.stream()
			.map(i -> new InquiryResponse(i.getId(), i.getCustomerId(),
					customerNames.getOrDefault(i.getCustomerId(), ""), i.getOwnerUserId(),
					userNames.get(i.getOwnerUserId()), i.getDealType(), i.getPropertyType(), i.getProvinceId(),
					i.getDistrictIds(), i.getNeighbourhoodIds(), locationText(i, hoods), i.getAreaMin(),
					i.getAreaMax(), i.getRoomTypes(), i.getBudgetMin(), i.getBudgetMax(), i.isMortgage(),
					i.isTradeIn(), i.getUrgencyNote(), i.getStatus(), i.getVisibility(), i.getDescription(), i.getCreatedAt(),
					i.getUpdatedAt()))
			.toList();
	}

	private String locationText(Inquiry i, Map<UUID, String> hoods) {
		String province = locations.provinceName(i.getProvinceId());
		if (province == null) {
			return "";
		}
		var parts = new ArrayList<String>();
		i.getNeighbourhoodIds().stream().map(hoods::get).filter(Objects::nonNull).forEach(parts::add);
		i.getDistrictIds().stream().map(locations::districtName).filter(Objects::nonNull).forEach(parts::add);
		return parts.isEmpty() ? province : String.join(", ", parts) + " / " + province;
	}

}
