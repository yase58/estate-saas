package tr.com.yavuzduran.matching;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.common.NotFoundException;
import tr.com.yavuzduran.customer.Customer;
import tr.com.yavuzduran.customer.CustomerService;
import tr.com.yavuzduran.inquiry.Inquiry;
import tr.com.yavuzduran.inquiry.InquirySaved;
import tr.com.yavuzduran.inquiry.InquiryService;
import tr.com.yavuzduran.listing.Listing;
import tr.com.yavuzduran.listing.ListingSaved;
import tr.com.yavuzduran.listing.ListingService;
import tr.com.yavuzduran.listing.ListingStatus;
import tr.com.yavuzduran.location.LocationService;
import tr.com.yavuzduran.matching.dto.MatchResponse;
import tr.com.yavuzduran.user.User;
import tr.com.yavuzduran.user.UserService;

/**
 * Keeps the office's matches up to date (#11): saving an inquiry rescores it against every active listing, saving a
 * listing rescores it against every open inquiry. Matches are shown to whoever sees the inquiry (its customer's
 * agent, the office admin).
 */
@Service
public class MatchingService {

	private static final Locale TR = Locale.forLanguageTag("tr");

	/** Strong matches the agent should phone about rather than just send. */
	static final int CALL_SCORE = 75;

	private final MatchRepository matches;

	private final InquiryService inquiries;

	private final ListingService listings;

	private final CustomerService customers;

	private final LocationService locations;

	private final UserService users;

	MatchingService(MatchRepository matches, InquiryService inquiries, ListingService listings,
			CustomerService customers, LocationService locations, UserService users) {
		this.matches = matches;
		this.inquiries = inquiries;
		this.listings = listings;
		this.customers = customers;
		this.locations = locations;
		this.users = users;
	}

	@EventListener
	@Transactional
	public void onInquirySaved(InquirySaved event) {
		var inquiry = inquiries.find(event.inquiryId()).orElse(null);
		if (inquiry == null) {
			return;
		}
		var existing = byOther(matches.findByInquiryId(inquiry.getId()), Match::getListingId);
		for (Listing listing : listings.withStatus(ListingStatus.ACTIVE)) {
			apply(existing.remove(listing.getId()), inquiry, listing);
		}
		matches.deleteAll(existing.values());
	}

	@EventListener
	@Transactional
	public void onListingSaved(ListingSaved event) {
		var listing = listings.get(event.listingId());
		var existing = byOther(matches.findByListingId(listing.getId()), Match::getInquiryId);
		for (Inquiry inquiry : inquiries.allOpen()) {
			apply(existing.remove(inquiry.getId()), inquiry, listing);
		}
		matches.deleteAll(existing.values());
	}

	@Transactional(readOnly = true)
	public List<MatchResponse> list(CurrentUser user, MatchFilter filter) {
		var all = matches.findAllByOrderByScoreDescUpdatedAtDesc()
			.stream()
			.filter(m -> filter.inquiryId() == null || m.getInquiryId().equals(filter.inquiryId()))
			.filter(m -> filter.listingId() == null || m.getListingId().equals(filter.listingId()))
			.filter(m -> filter.minScore() == null || m.getScore() >= filter.minScore())
			.filter(m -> filter.status() == null ? m.getStatus() != MatchStatus.DISMISSED
					: m.getStatus() == filter.status())
			.toList();
		var responses = responses(user, all);
		String q = filter.query() == null ? "" : filter.query().trim().toLowerCase(TR);
		UUID agent = user.isOfficeAdmin() ? filter.agentUserId() : null;
		return responses.stream()
			.filter(r -> filter.customerId() == null || r.customerId().equals(filter.customerId()))
			.filter(r -> agent == null || r.agentUserId().equals(agent))
			.filter(r -> q.isEmpty() || r.customerName().toLowerCase(TR).contains(q)
					|| r.listingTitle().toLowerCase(TR).contains(q))
			.toList();
	}

	@Transactional
	public MatchResponse changeStatus(CurrentUser user, UUID id, MatchStatus status) {
		var match = matches.findById(id).orElseThrow(() -> new NotFoundException("Eşleşme bulunamadı"));
		var response = responses(user, List.of(match));
		if (response.isEmpty()) {
			throw new NotFoundException("Eşleşme bulunamadı");
		}
		match.changeStatus(status);
		return responses(user, List.of(match)).getFirst();
	}

	private void apply(Match current, Inquiry inquiry, Listing listing) {
		var result = MatchingEngine.score(inquiry, listing).filter(r -> r.score() >= MatchingEngine.THRESHOLD);
		if (result.isEmpty()) {
			if (current != null) {
				matches.delete(current);
			}
			return;
		}
		var match = current != null ? current : new Match(inquiry.getId(), listing.getId());
		match.rescore(result.get().score(), result.get().reasons());
		if (current == null) {
			matches.save(match);
		}
	}

	private static Map<UUID, Match> byOther(List<Match> found, Function<Match, UUID> key) {
		return found.stream().collect(Collectors.toMap(key, m -> m, (a, b) -> a, HashMap::new));
	}

	/** Responses for the matches whose inquiry the caller may see (others are dropped). */
	private List<MatchResponse> responses(CurrentUser user, List<Match> found) {
		if (found.isEmpty()) {
			return List.of();
		}
		Map<UUID, Inquiry> visible = inquiries
			.visibleByIds(user, found.stream().map(Match::getInquiryId).distinct().toList())
			.stream()
			.collect(Collectors.toMap(Inquiry::getId, i -> i));
		var shown = found.stream().filter(m -> visible.containsKey(m.getInquiryId())).toList();
		if (shown.isEmpty()) {
			return List.of();
		}
		Map<UUID, Customer> customerById = customers
			.visibleByIds(user, visible.values().stream().map(Inquiry::getCustomerId).distinct().toList())
			.stream()
			.collect(Collectors.toMap(Customer::getId, c -> c));
		var listingIds = shown.stream().map(Match::getListingId).distinct().toList();
		Map<UUID, Listing> listingById = listings.getAll(listingIds)
			.stream()
			.collect(Collectors.toMap(Listing::getId, l -> l));
		Map<UUID, String> covers = listings.coverUrls(listingIds);
		Map<UUID, String> hoods = locations.neighbourhoodNames(
				listingById.values().stream().map(Listing::getNeighbourhoodId).filter(Objects::nonNull).toList());
		Map<UUID, String> userNames = users.list().stream().collect(Collectors.toMap(User::getId, User::getFullName));
		var result = new ArrayList<MatchResponse>();
		for (Match m : shown) {
			Inquiry i = visible.get(m.getInquiryId());
			Customer c = customerById.get(i.getCustomerId());
			Listing l = listingById.get(m.getListingId());
			if (c == null || l == null) {
				continue;
			}
			result.add(new MatchResponse(m.getId(), m.getScore(), m.getReasons(), m.getStatus(),
					suggestion(m, c), i.getId(), c.getId(), c.getFullName(), c.getPhone(), i.getOwnerUserId(),
					userNames.get(i.getOwnerUserId()), l.getId(), l.getTitle(), summary(l, hoods), l.getPrice(),
					covers.get(l.getId()), m.getUpdatedAt()));
		}
		return result;
	}

	private static SuggestedAction suggestion(Match m, Customer c) {
		if (m.getStatus() != MatchStatus.NEW || c.getPhone() == null) {
			return SuggestedAction.NONE;
		}
		return m.getScore() >= CALL_SCORE ? SuggestedAction.CALL : SuggestedAction.SEND_LISTING;
	}

	private String summary(Listing l, Map<UUID, String> hoods) {
		Integer area = l.getAreaNet() != null ? l.getAreaNet() : l.getAreaGross();
		String place = String.join(", ", java.util.stream.Stream
			.of(hoods.get(l.getNeighbourhoodId()), locations.districtName(l.getDistrictId()))
			.filter(Objects::nonNull)
			.toList());
		String province = locations.provinceName(l.getProvinceId());
		String location = province == null ? place : (place.isEmpty() ? province : place + " / " + province);
		return java.util.stream.Stream.of(l.getRoomType(), area == null ? null : area + " m²", location)
			.filter(s -> s != null && !s.isBlank())
			.collect(Collectors.joining(", "));
	}

}
