package tr.com.yavuzduran.matching;

import java.util.UUID;

/**
 * @param query       part of the customer's name or the listing title
 * @param agentUserId the customer's agent (office admins only)
 * @param status      null: everything except dismissed ones
 */
public record MatchFilter(String query, UUID customerId, UUID agentUserId, UUID inquiryId, UUID listingId,
		Integer minScore, MatchStatus status) {
}
