package tr.com.yavuzduran.inquiry.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

import tr.com.yavuzduran.inquiry.InquiryStatus;
import tr.com.yavuzduran.listing.DealType;
import tr.com.yavuzduran.listing.PropertyType;

/** @param locationText e.g. "Çankaya, Yenimahalle / Ankara" */
public record InquiryResponse(UUID id, UUID customerId, String customerName, UUID ownerUserId,
		@Schema(nullable = true) String ownerName, DealType dealType, PropertyType propertyType,
		@Schema(nullable = true) Integer provinceId, List<Integer> districtIds, List<UUID> neighbourhoodIds,
		String locationText, @Schema(nullable = true) Integer areaMin, @Schema(nullable = true) Integer areaMax,
		List<String> roomTypes, @Schema(nullable = true) BigDecimal budgetMin,
		@Schema(nullable = true) BigDecimal budgetMax, boolean mortgage, boolean tradeIn,
		@Schema(nullable = true) String urgencyNote, InquiryStatus status,
		tr.com.yavuzduran.common.Visibility visibility, String description, Instant createdAt,
		Instant updatedAt) {
}
