package tr.com.yavuzduran.listing.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

import tr.com.yavuzduran.listing.DealType;
import tr.com.yavuzduran.listing.DeedStatus;
import tr.com.yavuzduran.listing.Facade;
import tr.com.yavuzduran.listing.ListingStatus;
import tr.com.yavuzduran.listing.PropertyType;
import tr.com.yavuzduran.location.dto.LocationNamesResponse;

/** @param canEdit whether the caller may change it (its agent or the office admin) */
public record ListingResponse(UUID id, UUID ownerUserId, @Schema(nullable = true) String ownerName,
		DealType dealType, PropertyType propertyType, String title, ListingStatus status,
		@Schema(nullable = true) String contactName, @Schema(nullable = true) String contactPhone,
		@Schema(nullable = true) String source, @Schema(nullable = true) Integer provinceId,
		@Schema(nullable = true) Integer districtId, @Schema(nullable = true) UUID neighbourhoodId,
		LocationNamesResponse location, @Schema(nullable = true) String address, @Schema(nullable = true) BigDecimal price,
		@Schema(nullable = true) Integer areaGross, @Schema(nullable = true) Integer areaNet,
		@Schema(nullable = true) String roomType, @Schema(nullable = true) String floor,
		@Schema(nullable = true) Integer buildingAge, @Schema(nullable = true) DeedStatus deedStatus,
		List<Facade> facades, boolean mortgageEligible, String description, List<ListingImageResponse> images,
		tr.com.yavuzduran.common.Visibility visibility, boolean canEdit, Instant createdAt, Instant updatedAt) {
}
