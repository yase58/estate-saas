package tr.com.yavuzduran.listing;

import java.util.UUID;

/** List filters; {@code query} matches title or address fuzzily. */
public record ListingFilter(String query, DealType dealType, PropertyType propertyType, ListingStatus status,
		Integer provinceId, Integer districtId, UUID ownerUserId) {
}
