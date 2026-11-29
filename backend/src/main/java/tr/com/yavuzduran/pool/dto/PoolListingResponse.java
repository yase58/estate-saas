package tr.com.yavuzduran.pool.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

import tr.com.yavuzduran.common.Visibility;
import tr.com.yavuzduran.listing.DealType;
import tr.com.yavuzduran.listing.PropertyType;

/**
 * A pooled listing of another office. Office, agent and description are only set for POOL_OPEN listings or after
 * the holding office accepted the caller's contact request.
 *
 * @param contactRequest the caller's latest request about it (PENDING, ACCEPTED, DECLINED), if any
 */
public record PoolListingResponse(UUID id, Visibility visibility, DealType dealType, PropertyType propertyType,
		String title, String locationText, @Schema(nullable = true) BigDecimal price,
		@Schema(nullable = true) Integer areaGross, @Schema(nullable = true) Integer areaNet,
		@Schema(nullable = true) String roomType, @Schema(nullable = true) String floor,
		@Schema(nullable = true) Integer buildingAge, @Schema(nullable = true) String deedStatus,
		boolean mortgageEligible, @Schema(nullable = true) String description,
		@Schema(nullable = true) String officeName, @Schema(nullable = true) String agentName,
		@Schema(nullable = true) String agentEmail, @Schema(nullable = true) String contactRequest, Instant updatedAt) {
}
