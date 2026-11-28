package tr.com.yavuzduran.pitch.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PitchTemplateRequest(@NotBlank @Size(max = 60) String name, @NotBlank @Size(max = 4000) String body) {
}
