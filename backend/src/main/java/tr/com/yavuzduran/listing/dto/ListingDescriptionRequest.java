package tr.com.yavuzduran.listing.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ListingDescriptionRequest(@NotNull @Size(max = 100_000) String description) {
}
