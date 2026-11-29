package tr.com.yavuzduran.platform.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Office settings; a null quota means unlimited. */
public record OfficeRequest(@NotBlank @Size(max = 120) String name, boolean active,
		@NotBlank @Pattern(regexp = "TRIAL|STANDARD|PRO") String plan, @Min(1) Integer maxUsers,
		@Min(1) Integer maxStorageMb, @Min(0) Integer maxSttMinutes) {
}
