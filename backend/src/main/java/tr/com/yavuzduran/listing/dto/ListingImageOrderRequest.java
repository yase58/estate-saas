package tr.com.yavuzduran.listing.dto;

import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.NotNull;

public record ListingImageOrderRequest(@NotNull List<@NotNull UUID> imageIds) {
}
