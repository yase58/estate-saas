package tr.com.yavuzduran.inquiry.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record InquiryDescriptionRequest(@NotNull @Size(max = 100_000) String description) {
}
