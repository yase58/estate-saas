package tr.com.yavuzduran.pool;

import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.common.BadRequestException;
import tr.com.yavuzduran.common.Ids;
import tr.com.yavuzduran.common.NotFoundException;
import tr.com.yavuzduran.common.Visibility;
import tr.com.yavuzduran.inquiry.InquiryService;
import tr.com.yavuzduran.listing.DealType;
import tr.com.yavuzduran.listing.ListingService;
import tr.com.yavuzduran.listing.PropertyType;
import tr.com.yavuzduran.location.LocationService;
import tr.com.yavuzduran.pool.dto.ContactRequestCreate;
import tr.com.yavuzduran.pool.dto.ContactRequestResponse;
import tr.com.yavuzduran.pool.dto.PoolInquiryResponse;
import tr.com.yavuzduran.pool.dto.PoolListingResponse;
import tr.com.yavuzduran.tenant.TenantContext;
import tr.com.yavuzduran.tenant.TenantService;
import tr.com.yavuzduran.user.UserService;

/**
 * The shared pool between offices (#16). Other offices' records are read only through the {@code pool_*()}
 * SECURITY DEFINER functions (V16), which already leave out contact details, addresses and customers. Contact
 * requests are rows shared by the two offices involved (RLS policies in V16); they are accessed with plain SQL
 * because the Hibernate tenant filter would hide the side that is not {@code tenant_id}.
 */
@Service
public class PoolService {

	private static final int LIMIT = 300;

	private final JdbcTemplate jdbc;

	private final LocationService locations;

	private final UserService users;

	private final TenantService tenants;

	private final ListingService listings;

	private final InquiryService inquiries;

	private final tr.com.yavuzduran.audit.AuditService audit;

	PoolService(JdbcTemplate jdbc, LocationService locations, UserService users, TenantService tenants,
			ListingService listings, InquiryService inquiries, tr.com.yavuzduran.audit.AuditService audit) {
		this.audit = audit;
		this.jdbc = jdbc;
		this.locations = locations;
		this.users = users;
		this.tenants = tenants;
		this.listings = listings;
		this.inquiries = inquiries;
	}

	// ---- pooled records of other offices

	/** All pooled listings of other offices (server side: includes the opaque tenant id). */
	public List<PoolListing> poolListings() {
		return jdbc.query("select * from pool_listings() order by updated_at desc", PoolService::listing);
	}

	public Optional<PoolListing> poolListing(UUID id) {
		return jdbc.query("select * from pool_listings() where id = ?", PoolService::listing, id).stream().findFirst();
	}

	public List<PoolInquiry> poolInquiries() {
		return jdbc.query("select * from pool_inquiries() order by updated_at desc", PoolService::inquiry);
	}

	@Transactional(readOnly = true)
	public List<PoolListingResponse> listings(CurrentUser user, DealType dealType, PropertyType propertyType,
			Integer provinceId) {
		var mine = myRequests(user);
		return poolListings().stream()
			.filter(l -> dealType == null || l.dealType().equals(dealType.name()))
			.filter(l -> propertyType == null || l.propertyType().equals(propertyType.name()))
			.filter(l -> provinceId == null || provinceId.equals(l.provinceId()))
			.limit(LIMIT)
			.map(l -> response(l, mine.get(l.id())))
			.toList();
	}

	@Transactional(readOnly = true)
	public PoolListingResponse listing(CurrentUser user, UUID id) {
		var l = poolListing(id).orElseThrow(() -> new NotFoundException("İlan havuzda bulunamadı"));
		return response(l, myRequests(user).get(id));
	}

	@Transactional(readOnly = true)
	public List<PoolInquiryResponse> inquiries(CurrentUser user, DealType dealType, PropertyType propertyType,
			Integer provinceId) {
		var mine = myRequests(user);
		return poolInquiries().stream()
			.filter(i -> dealType == null || i.dealType().equals(dealType.name()))
			.filter(i -> propertyType == null || i.propertyType().equals(propertyType.name()))
			.filter(i -> provinceId == null || provinceId.equals(i.provinceId()))
			.limit(LIMIT)
			.map(i -> {
				var request = mine.get(i.id());
				boolean accepted = request != null && "ACCEPTED".equals(request.status());
				return new PoolInquiryResponse(i.id(), i.visibility(), DealType.valueOf(i.dealType()),
						PropertyType.valueOf(i.propertyType()), locationText(i.provinceId(), i.districtIds(), null),
						i.areaMin(), i.areaMax(), i.roomTypes(), i.budgetMin(), i.budgetMax(), i.mortgage(),
						accepted ? request.responderOffice() : i.officeName(),
						accepted ? request.responderName() : i.agentName(),
						accepted ? request.responderEmail() : i.agentEmail(), request == null ? null : request.status(),
						i.updatedAt());
			})
			.toList();
	}

	/** Response for a pooled listing; an accepted contact request reveals who holds it. */
	public PoolListingResponse response(PoolListing l, ContactRequestResponse request) {
		boolean accepted = request != null && "ACCEPTED".equals(request.status());
		return new PoolListingResponse(l.id(), l.visibility(), DealType.valueOf(l.dealType()),
				PropertyType.valueOf(l.propertyType()), l.title(),
				locationText(l.provinceId(), l.districtId() == null ? List.of() : List.of(l.districtId()),
						l.neighbourhoodName()),
				l.price(), l.areaGross(), l.areaNet(), l.roomType(), l.floor(), l.buildingAge(), l.deedStatus(),
				l.mortgageEligible(), accepted ? request.responderOffice() : l.officeName(),
				accepted ? request.responderName() : l.agentName(), accepted ? request.responderEmail() : l.agentEmail(),
				request == null ? null : request.status(), l.updatedAt());
	}

	private String locationText(Integer provinceId, List<Integer> districtIds, String neighbourhood) {
		String province = locations.provinceName(provinceId);
		if (province == null) {
			return "";
		}
		var parts = new ArrayList<String>();
		if (neighbourhood != null) {
			parts.add(neighbourhood);
		}
		districtIds.stream().map(locations::districtName).filter(Objects::nonNull).forEach(parts::add);
		return parts.isEmpty() ? province : String.join(", ", parts) + " / " + province;
	}

	// ---- contact requests

	@Transactional
	public ContactRequestResponse requestContact(CurrentUser user, ContactRequestCreate request) {
		UUID target;
		String title;
		if (request.subjectType() == ContactRequestCreate.SubjectKind.LISTING) {
			var l = poolListing(request.subjectId()).orElseThrow(() -> new NotFoundException("İlan havuzda bulunamadı"));
			target = l.tenantId();
			title = l.title();
		}
		else {
			var i = poolInquiries().stream()
				.filter(x -> x.id().equals(request.subjectId()))
				.findFirst()
				.orElseThrow(() -> new NotFoundException("Talep havuzda bulunamadı"));
			target = i.tenantId();
			title = inquiryTitle(i);
		}
		var earlier = myRequests(user).get(request.subjectId());
		if (earlier != null && "ACCEPTED".equals(earlier.status())) {
			throw new BadRequestException("Bu kayıt için iletişim bilgileri zaten paylaşıldı");
		}
		var me = users.findForAuth(user.userId()).orElseThrow();
		UUID id = Ids.newId();
		jdbc.update("insert into contact_requests (id, tenant_id, requester_user_id, requester_name, requester_email, "
				+ "requester_office, target_tenant_id, subject_type, subject_id, subject_title, message) "
				+ "values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", id, TenantContext.require(), user.userId(),
				me.getFullName(), me.getEmail(), tenants.current().getName(), target, request.subjectType().name(),
				request.subjectId(), title, request.message() == null ? "" : request.message().strip());
		return find(id).orElseThrow();
	}

	/**
	 * Requests the caller's office sent and received. Agents see the ones they sent and the ones about their own
	 * listings and inquiries; the office admin sees all of the office.
	 */
	@Transactional(readOnly = true)
	public List<ContactRequestResponse> contactRequests(CurrentUser user) {
		UUID office = TenantContext.require();
		if (user.isOfficeAdmin()) {
			return jdbc.query("select * from contact_requests where tenant_id = ? or target_tenant_id = ? "
					+ "order by created_at desc limit 500", (rs, i) -> contactRequest(rs, office), office, office);
		}
		// an agent: what they sent, and what was asked about their own listings and inquiries (RLS scopes the
		// joined tables to this office, so only incoming requests can match them)
		return jdbc.query("select r.* from contact_requests r "
				+ "left join listings l on r.subject_type = 'LISTING' and l.id = r.subject_id "
				+ "left join inquiries i on r.subject_type = 'INQUIRY' and i.id = r.subject_id "
				+ "where (r.tenant_id = ? and r.requester_user_id = ?) "
				+ "or (r.target_tenant_id = ? and (l.owner_user_id = ? or i.owner_user_id = ?)) "
				+ "order by r.created_at desc limit 500", (rs, i) -> contactRequest(rs, office), office, user.userId(),
				office, user.userId(), user.userId());
	}

	@Transactional
	public ContactRequestResponse answer(CurrentUser user, UUID id, boolean accept, String note) {
		var request = find(id).filter(ContactRequestResponse::incoming)
			.filter(r -> user.isOfficeAdmin() || mayAnswerOrSent(user, r))
			.orElseThrow(() -> new NotFoundException("İstek bulunamadı"));
		if (!"PENDING".equals(request.status())) {
			throw new BadRequestException("Bu istek zaten yanıtlandı");
		}
		UUID requesterOffice = jdbc.queryForObject("select tenant_id from contact_requests where id = ?", UUID.class, id);
		if (accept && !Boolean.TRUE.equals(
				jdbc.queryForObject("select app_office_takes_part(?)", Boolean.class, requesterOffice))) {
			throw new BadRequestException("İsteyen ofis artık sistemde etkin değil");
		}
		var me = users.findForAuth(user.userId()).orElseThrow();
		String cleanNote = note == null || note.isBlank() ? null : note.strip();
		int updated;
		if (accept) {
			updated = jdbc.update("update contact_requests set status = 'ACCEPTED', responder_name = ?, "
					+ "responder_email = ?, responder_office = ?, response_note = ?, responded_at = now(), "
					+ "updated_at = now() where id = ? and status = 'PENDING'", me.getFullName(), me.getEmail(),
					tenants.current().getName(), cleanNote, id);
		}
		else {
			updated = jdbc.update("update contact_requests set status = 'DECLINED', response_note = ?, "
					+ "responded_at = now(), updated_at = now() where id = ? and status = 'PENDING'", cleanNote, id);
		}
		if (updated == 0) {
			throw new BadRequestException("Bu istek zaten yanıtlandı");
		}
		if (accept) {
			audit.record(user, tr.com.yavuzduran.audit.AuditAction.CONTACT_SHARED, request.subjectType(),
					request.subjectId(), request.requesterOffice() + ", " + request.requesterName());
		}
		return find(id).orElseThrow();
	}

	/** The caller's latest request per pooled record, for showing its state next to the record. */
	private Map<UUID, ContactRequestResponse> myRequests(CurrentUser user) {
		UUID office = TenantContext.require();
		var map = new HashMap<UUID, ContactRequestResponse>();
		jdbc.query("select * from contact_requests where tenant_id = ? and requester_user_id = ? "
				+ "order by created_at", (rs, i) -> contactRequest(rs, office), office, user.userId())
			// an accepted request stays the answer for that record
			.forEach(r -> map.merge(r.subjectId(), r, (old, next) -> "ACCEPTED".equals(old.status()) ? old : next));
		return map;
	}

	/** Contact requests by the caller's office about pooled listings, for pool matches. */
	public Map<UUID, ContactRequestResponse> requestsBy(CurrentUser user) {
		return myRequests(user);
	}

	private Optional<ContactRequestResponse> find(UUID id) {
		UUID office = TenantContext.require();
		return jdbc.query("select * from contact_requests where id = ? and (tenant_id = ? or target_tenant_id = ?)",
				(rs, i) -> contactRequest(rs, office), id, office, office).stream().findFirst();
	}

	private boolean mayAnswerOrSent(CurrentUser user, ContactRequestResponse r) {
		if (!r.incoming()) {
			return jdbc.queryForObject("select requester_user_id from contact_requests where id = ?", UUID.class,
					r.id()).equals(user.userId());
		}
		if ("LISTING".equals(r.subjectType())) {
			return listings.getAll(List.of(r.subjectId()))
				.stream()
				.anyMatch(l -> l.getOwnerUserId().equals(user.userId()));
		}
		return inquiries.find(r.subjectId()).filter(i -> i.getOwnerUserId().equals(user.userId())).isPresent();
	}

	private String inquiryTitle(PoolInquiry i) {
		String what = switch (i.propertyType()) {
			case "APARTMENT" -> "Daire";
			case "VILLA" -> "Villa";
			case "DETACHED" -> "Müstakil ev";
			case "LAND" -> "Arsa";
			default -> "İşyeri";
		};
		String deal = "RENT".equals(i.dealType()) ? "kiralık" : "satılık";
		String where = locationText(i.provinceId(), i.districtIds(), null);
		return deal.substring(0, 1).toUpperCase(new java.util.Locale("tr")) + deal.substring(1) + " " + what.toLowerCase(new java.util.Locale("tr"))
				+ " arayışı" + (where.isEmpty() ? "" : ", " + where);
	}

	// ---- row mapping

	private static PoolListing listing(ResultSet rs, int row) throws SQLException {
		return new PoolListing(rs.getObject("id", UUID.class), rs.getObject("tenant_id", UUID.class),
				Visibility.valueOf(rs.getString("visibility")), rs.getString("deal_type"),
				rs.getString("property_type"), rs.getString("title"), (Integer) rs.getObject("province_id"),
				(Integer) rs.getObject("district_id"), rs.getString("neighbourhood_name"), rs.getBigDecimal("price"),
				(Integer) rs.getObject("area_gross"), (Integer) rs.getObject("area_net"), rs.getString("room_type"),
				rs.getString("floor"), rs.getObject("building_age") == null ? null : rs.getInt("building_age"),
				rs.getString("deed_status"), rs.getBoolean("mortgage_eligible"), rs.getString("office_name"), rs.getString("agent_name"), rs.getString("agent_email"),
				rs.getTimestamp("updated_at").toInstant());
	}

	private static PoolInquiry inquiry(ResultSet rs, int row) throws SQLException {
		return new PoolInquiry(rs.getObject("id", UUID.class), rs.getObject("tenant_id", UUID.class),
				Visibility.valueOf(rs.getString("visibility")), rs.getString("deal_type"),
				rs.getString("property_type"), (Integer) rs.getObject("province_id"),
				ints(rs.getArray("district_ids")), (Integer) rs.getObject("area_min"),
				(Integer) rs.getObject("area_max"), strings(rs.getArray("room_types")), rs.getBigDecimal("budget_min"),
				rs.getBigDecimal("budget_max"), rs.getBoolean("mortgage"), rs.getString("office_name"),
				rs.getString("agent_name"), rs.getString("agent_email"), rs.getTimestamp("updated_at").toInstant());
	}

	private static ContactRequestResponse contactRequest(ResultSet rs, UUID office) throws SQLException {
		boolean incoming = office.equals(rs.getObject("target_tenant_id", UUID.class));
		var responded = rs.getTimestamp("responded_at");
		return new ContactRequestResponse(rs.getObject("id", UUID.class), incoming, rs.getString("subject_type"),
				rs.getObject("subject_id", UUID.class), rs.getString("subject_title"), rs.getString("message"),
				rs.getString("status"), rs.getString("requester_name"), rs.getString("requester_email"),
				rs.getString("requester_office"), rs.getString("responder_name"), rs.getString("responder_email"),
				rs.getString("responder_office"), rs.getString("response_note"),
				rs.getTimestamp("created_at").toInstant(), responded == null ? null : responded.toInstant());
	}

	private static List<Integer> ints(Array array) throws SQLException {
		return array == null ? List.of() : Arrays.stream((Integer[]) array.getArray()).toList();
	}

	private static List<String> strings(Array array) throws SQLException {
		return array == null ? List.of() : Arrays.stream((String[]) array.getArray()).toList();
	}

	static Instant now() {
		return Instant.now();
	}

}
