package tr.com.yavuzduran.matching;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.jobrunr.jobs.annotations.Job;
import org.jobrunr.jobs.annotations.Recurring;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.common.NotFoundException;
import tr.com.yavuzduran.customer.CustomerService;
import tr.com.yavuzduran.inquiry.Inquiry;
import tr.com.yavuzduran.inquiry.InquirySaved;
import tr.com.yavuzduran.inquiry.InquiryService;
import tr.com.yavuzduran.listing.DealType;
import tr.com.yavuzduran.listing.ListingSaved;
import tr.com.yavuzduran.listing.ListingService;
import tr.com.yavuzduran.listing.ListingStatus;
import tr.com.yavuzduran.listing.PropertyType;
import tr.com.yavuzduran.matching.dto.PoolMatchResponse;
import tr.com.yavuzduran.pool.PoolListing;
import tr.com.yavuzduran.pool.PoolService;
import tr.com.yavuzduran.tenant.TenantContext;
import tr.com.yavuzduran.tenant.TenantJobs;

/**
 * Cross-office matching (#16): this office's open inquiries against other offices' pooled listings, with the same
 * rules as {@link MatchingEngine}. Results live in the inquiry's office. A pooled listing saved in one office is
 * matched in every other office by a job running in that office's own tenant context.
 */
@Service
public class PoolMatchingService {

	private static final Logger log = LoggerFactory.getLogger(PoolMatchingService.class);

	private final PoolMatchRepository matches;

	private final PoolService pool;

	private final InquiryService inquiries;

	private final ListingService listings;

	private final CustomerService customers;

	private final TenantJobs jobs;

	private final JdbcTemplate jdbc;

	private final TransactionTemplate tx;

	PoolMatchingService(PoolMatchRepository matches, PoolService pool, InquiryService inquiries,
			ListingService listings, CustomerService customers, TenantJobs jobs, JdbcTemplate jdbc,
			TransactionTemplate tx) {
		this.matches = matches;
		this.pool = pool;
		this.inquiries = inquiries;
		this.listings = listings;
		this.customers = customers;
		this.jobs = jobs;
		this.jdbc = jdbc;
		this.tx = new TransactionTemplate(tx.getTransactionManager());
		this.tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
	}

	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
	public void onInquirySaved(InquirySaved event) {
		safely(() -> tx.executeWithoutResult(s -> recalculateInquiry(event.inquiryId())));
	}

	/** A pooled listing changed: every other office re-matches it in its own context. */
	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
	public void onListingSaved(ListingSaved event) {
		safely(() -> {
			boolean pooled = tx.execute(s -> listings.getAll(List.of(event.listingId()))
				.stream()
				.anyMatch(l -> l.getVisibility().pooled()));
			if (!pooled) {
				return;
			}
			UUID own = TenantContext.require();
			for (UUID tenant : jdbc.queryForList("select * from app_active_office_ids()", UUID.class)) {
				if (!tenant.equals(own)) {
					jobs.enqueueIn(tenant, t -> new RecalculatePoolListing(t, event.listingId()));
				}
			}
		});
	}

	void recalculateInquiry(UUID inquiryId) {
		var inquiry = inquiries.find(inquiryId).orElse(null);
		var existing = byListing(matches.findByInquiryId(inquiryId));
		if (inquiry != null) {
			for (PoolListing listing : pool.poolListings()) {
				apply(existing.remove(listing.id()), inquiry, listing);
			}
		}
		existing.values().forEach(this::drop);
	}

	/** Job body, in the office whose inquiries are matched. */
	void recalculateListing(UUID listingId) {
		tx.executeWithoutResult(s -> {
			var listing = pool.poolListing(listingId).orElse(null);
			var existing = matches.findByListingId(listingId)
				.stream()
				.collect(Collectors.toMap(PoolMatch::getInquiryId, Function.identity(), (a, b) -> a, HashMap::new));
			if (listing != null) {
				for (Inquiry inquiry : inquiries.allOpen()) {
					apply(existing.remove(inquiry.getId()), inquiry, listing);
				}
			}
			existing.values().forEach(this::drop);
		});
	}

	/** Nightly: pooled listings that left the pool, closed offices and closed inquiries leave no stale matches. */
	@Recurring(id = "pool-matching", cron = "15 4 * * *", zoneId = "Europe/Istanbul")
	@Job(name = "Re-match inquiries with the shared pool")
	public void recalculateAll() {
		for (UUID tenant : jdbc.queryForList("select * from app_active_office_ids()", UUID.class)) {
			try {
				TenantContext.run(tenant, () -> tx.executeWithoutResult(s -> {
					var listingsNow = pool.poolListings();
					var open = inquiries.allOpen();
					var openIds = open.stream().map(Inquiry::getId).collect(Collectors.toSet());
					var byInquiry = matches.findAll()
						.stream()
						.collect(Collectors.groupingBy(PoolMatch::getInquiryId));
					byInquiry.forEach((inquiryId, list) -> {
						if (!openIds.contains(inquiryId)) {
							list.forEach(this::drop);
						}
					});
					for (Inquiry inquiry : open) {
						var existing = byListing(byInquiry.getOrDefault(inquiry.getId(), List.of()));
						for (PoolListing listing : listingsNow) {
							apply(existing.remove(listing.id()), inquiry, listing);
						}
						existing.values().forEach(this::drop);
					}
				}));
			}
			catch (RuntimeException ex) {
				log.error("Pool matching failed for tenant {}", tenant, ex);
			}
		}
	}

	/** Active pool matches of the inquiries the caller sees, with the listing as the pool shows it now. */
	@Transactional(readOnly = true)
	public List<PoolMatchResponse> list(CurrentUser user, UUID inquiryId) {
		var all = matches.findByActiveTrueOrderByScoreDescUpdatedAtDesc()
			.stream()
			.filter(m -> inquiryId == null || m.getInquiryId().equals(inquiryId))
			.filter(m -> m.getStatus() != MatchStatus.DISMISSED)
			.toList();
		return responses(user, all);
	}

	@Transactional
	public PoolMatchResponse changeStatus(CurrentUser user, UUID id, MatchStatus status) {
		var match = matches.findById(id).filter(PoolMatch::isActive).orElse(null);
		if (match == null || responses(user, List.of(match)).isEmpty()) {
			throw new NotFoundException("Eşleşme bulunamadı");
		}
		match.changeStatus(status);
		return responses(user, List.of(match)).getFirst();
	}

	/** New pool matches of the caller's inquiries since a moment (morning briefing, #18). */
	@Transactional(readOnly = true)
	public List<PoolMatchResponse> newSince(CurrentUser user, Instant since) {
		return list(user, null).stream()
			.filter(m -> m.status() == MatchStatus.NEW && m.createdAt().isAfter(since))
			.toList();
	}

	private List<PoolMatchResponse> responses(CurrentUser user, List<PoolMatch> found) {
		if (found.isEmpty()) {
			return List.of();
		}
		var visible = inquiries.visibleByIds(user, found.stream().map(PoolMatch::getInquiryId).distinct().toList())
			.stream()
			.collect(Collectors.toMap(Inquiry::getId, Function.identity()));
		if (visible.isEmpty()) {
			return List.of();
		}
		var listingsNow = pool.poolListings().stream().collect(Collectors.toMap(PoolListing::id, Function.identity()));
		var requests = pool.requestsBy(user);
		var names = customers.namesOf(visible.values().stream().map(Inquiry::getCustomerId).toList());
		return found.stream()
			.filter(m -> visible.containsKey(m.getInquiryId()) && listingsNow.containsKey(m.getListingId()))
			.map(m -> {
				var inquiry = visible.get(m.getInquiryId());
				return new PoolMatchResponse(m.getId(), m.getScore(), m.getReasons(), m.getStatus(),
						m.getStatus() != MatchStatus.NEW ? SuggestedAction.NONE
								: m.getScore() >= 75 ? SuggestedAction.CALL : SuggestedAction.SEND_LISTING,
						inquiry.getId(), inquiry.getCustomerId(), names.getOrDefault(inquiry.getCustomerId(), ""),
						inquiry.getOwnerUserId(),
						pool.response(listingsNow.get(m.getListingId()), requests.get(m.getListingId())),
						m.getCreatedAt(), m.getUpdatedAt());
			})
			.toList();
	}

	private void apply(PoolMatch current, Inquiry inquiry, PoolListing listing) {
		var result = MatchingEngine.score(inquiry, facts(listing)).filter(r -> r.score() >= MatchingEngine.THRESHOLD);
		if (result.isEmpty()) {
			if (current != null) {
				drop(current);
			}
			return;
		}
		var match = current != null ? current : new PoolMatch(inquiry.getId(), listing.id(), listing.tenantId());
		match.rescore(result.get().score(), result.get().reasons());
		if (current == null) {
			matches.save(match);
		}
	}

	/** Neighbourhoods are per office, so a pooled listing matches on province and district only. */
	private static ListingFacts facts(PoolListing l) {
		return new ListingFacts(ListingStatus.ACTIVE, DealType.valueOf(l.dealType()),
				PropertyType.valueOf(l.propertyType()), l.provinceId(), l.districtId(), null, l.price(), l.areaNet(),
				l.areaGross(), l.roomType(), l.mortgageEligible());
	}

	private void drop(PoolMatch match) {
		if (match.getStatus() == MatchStatus.NEW) {
			matches.delete(match);
		}
		else {
			match.deactivate();
		}
	}

	private static Map<UUID, PoolMatch> byListing(List<PoolMatch> found) {
		return found.stream()
			.collect(Collectors.toMap(PoolMatch::getListingId, Function.identity(), (a, b) -> a, HashMap::new));
	}

	private static void safely(Runnable work) {
		try {
			work.run();
		}
		catch (DataIntegrityViolationException ex) {
			try {
				work.run();
			}
			catch (RuntimeException again) {
				log.warn("Pool matching failed; the nightly run catches up", again);
			}
		}
		catch (RuntimeException ex) {
			log.warn("Pool matching failed; the nightly run catches up", ex);
		}
	}

}
