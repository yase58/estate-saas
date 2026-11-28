package tr.com.yavuzduran.project.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ProjectDescriptionRequest(@NotNull @Size(max = 100_000) String description) {
}
