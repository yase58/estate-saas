package tr.com.yavuzduran.listing.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import tr.com.yavuzduran.listing.DealType;
import tr.com.yavuzduran.listing.DeedStatus;
import tr.com.yavuzduran.listing.Facade;
import tr.com.yavuzduran.listing.ListingStatus;
import tr.com.yavuzduran.listing.PropertyType;

/**
 * Create/edit form of a listing. Location ids come from {@code /locations}.
 *
 * @param ownerUserId responsible agent; only the office admin may assign someone else
 * @param visibility  shared pool (#16); PRIVATE when omitted
 */
public record ListingRequest(
		@NotNull DealType dealType,
		@NotNull PropertyType propertyType,
		@NotBlank @Size(max = 160) String title,
		@NotNull ListingStatus status,
		@Size(max = 160) String contactName,
		@Size(max = 32) String contactPhone,
		@Size(max = 120) String source,
		Integer provinceId,
		Integer districtId,
		UUID neighbourhoodId,
		@Size(max = 500) String address,
		@DecimalMin("0") @Digits(integer = 13, fraction = 2) BigDecimal price,
		@Min(0) @Max(1_000_000) Integer areaGross,
		@Min(0) @Max(1_000_000) Integer areaNet,
		@Size(max = 20) String roomType,
		@Size(max = 40) String floor,
		@Min(0) @Max(500) Integer buildingAge,
		DeedStatus deedStatus,
		@Size(max = 4) List<@NotNull Facade> facades,
		boolean mortgageEligible,
		UUID ownerUserId,
		tr.com.yavuzduran.common.Visibility visibility) {
}
