package tr.com.yavuzduran.pool.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

import tr.com.yavuzduran.common.Visibility;
import tr.com.yavuzduran.listing.DealType;
import tr.com.yavuzduran.listing.PropertyType;

/** A pooled inquiry of another office; never says who the customer is. */
public record PoolInquiryResponse(UUID id, Visibility visibility, DealType dealType, PropertyType propertyType,
		String locationText, @Schema(nullable = true) Integer areaMin, @Schema(nullable = true) Integer areaMax,
		List<String> roomTypes, @Schema(nullable = true) BigDecimal budgetMin,
		@Schema(nullable = true) BigDecimal budgetMax, boolean mortgage, @Schema(nullable = true) String officeName,
		@Schema(nullable = true) String agentName, @Schema(nullable = true) String agentEmail,
		@Schema(nullable = true) String contactRequest, Instant updatedAt) {
}
