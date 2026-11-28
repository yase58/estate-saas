package tr.com.yavuzduran.listing.dto;

import java.util.UUID;

import tr.com.yavuzduran.listing.ListingImage;

/** @param url relative to the API root */
public record ListingImageResponse(UUID id, String url, String contentType, long size, int position) {

	public static ListingImageResponse of(ListingImage i) {
		return new ListingImageResponse(i.getId(), "/listings/" + i.getListingId() + "/images/" + i.getId(),
				i.getContentType(), i.getSize(), i.getPosition());
	}

}
