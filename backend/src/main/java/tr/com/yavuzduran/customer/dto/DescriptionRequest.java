package tr.com.yavuzduran.customer.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record DescriptionRequest(@NotNull @Size(max = 100_000) String description) {
}
