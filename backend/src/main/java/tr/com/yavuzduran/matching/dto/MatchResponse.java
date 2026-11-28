package tr.com.yavuzduran.matching.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

import tr.com.yavuzduran.matching.MatchStatus;
import tr.com.yavuzduran.matching.SuggestedAction;

/**
 * A match with what the agent needs to act: who, which listing, why, and what to do next.
 *
 * @param listingSummary e.g. "3+1, 140 m², Çukurambar, Çankaya / Ankara"
 */
public record MatchResponse(UUID id, int score, List<String> reasons, MatchStatus status,
		SuggestedAction suggestedAction, UUID inquiryId, UUID customerId, String customerName,
		@Schema(nullable = true) String customerPhone, UUID agentUserId, @Schema(nullable = true) String agentName,
		UUID listingId, String listingTitle, String listingSummary, @Schema(nullable = true) BigDecimal listingPrice,
		@Schema(nullable = true) String listingCoverUrl, Instant updatedAt) {
}
