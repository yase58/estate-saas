package tr.com.yavuzduran.matching;

import java.math.BigDecimal;
import java.util.UUID;

import tr.com.yavuzduran.listing.DealType;
import tr.com.yavuzduran.listing.Listing;
import tr.com.yavuzduran.listing.ListingStatus;
import tr.com.yavuzduran.listing.PropertyType;

/**
 * What matching needs to know about a listing: an own listing, or one of another office from the shared pool (#16),
 * whose neighbourhood is null because neighbourhood lists are per office.
 */
record ListingFacts(ListingStatus status, DealType dealType, PropertyType propertyType, Integer provinceId,
		Integer districtId, UUID neighbourhoodId, BigDecimal price, Integer areaNet, Integer areaGross, String roomType,
		boolean mortgageEligible) {

	static ListingFacts of(Listing l) {
		return new ListingFacts(l.getStatus(), l.getDealType(), l.getPropertyType(), l.getProvinceId(),
				l.getDistrictId(), l.getNeighbourhoodId(), l.getPrice(), l.getAreaNet(), l.getAreaGross(),
				l.getRoomType(), l.isMortgageEligible());
	}

}
