package tr.com.yavuzduran.inquiry.dto;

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

import tr.com.yavuzduran.inquiry.InquiryStatus;
import tr.com.yavuzduran.listing.DealType;
import tr.com.yavuzduran.listing.PropertyType;

/** Create/edit form of an inquiry; the customer cannot change after creation. */
public record InquiryRequest(
		@NotNull UUID customerId,
		@NotNull DealType dealType,
		@NotNull PropertyType propertyType,
		Integer provinceId,
		@Size(max = 30) List<@NotNull Integer> districtIds,
		@Size(max = 60) List<@NotNull UUID> neighbourhoodIds,
		@Min(0) @Max(1_000_000) Integer areaMin,
		@Min(0) @Max(1_000_000) Integer areaMax,
		@Size(max = 20) List<@NotBlank @Size(max = 20) String> roomTypes,
		@DecimalMin("0") @Digits(integer = 13, fraction = 2) BigDecimal budgetMin,
		@DecimalMin("0") @Digits(integer = 13, fraction = 2) BigDecimal budgetMax,
		boolean mortgage,
		boolean tradeIn,
		@Size(max = 1000) String urgencyNote,
		@NotNull InquiryStatus status,
		tr.com.yavuzduran.common.Visibility visibility) {
}
