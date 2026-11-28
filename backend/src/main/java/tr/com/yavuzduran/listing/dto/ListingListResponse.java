package tr.com.yavuzduran.listing.dto;

import java.util.List;

public record ListingListResponse(List<ListingResponse> items, long total, int page, int size) {
}
