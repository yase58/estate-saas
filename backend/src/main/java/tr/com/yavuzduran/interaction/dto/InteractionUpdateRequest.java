package tr.com.yavuzduran.interaction.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record InteractionUpdateRequest(@NotBlank @Size(max = 20_000) String body) {
}
