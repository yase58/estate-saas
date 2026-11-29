package tr.com.yavuzduran.matching.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import tr.com.yavuzduran.matching.MatchStatus;
import tr.com.yavuzduran.matching.SuggestedAction;
import tr.com.yavuzduran.pool.dto.PoolListingResponse;

/** An own inquiry matching another office's pooled listing (#16). */
public record PoolMatchResponse(UUID id, int score, List<String> reasons, MatchStatus status,
		SuggestedAction suggestedAction, UUID inquiryId, UUID customerId, String customerName, UUID agentUserId,
		PoolListingResponse listing, Instant createdAt, Instant updatedAt) {
}
