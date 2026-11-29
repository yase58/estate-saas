package tr.com.yavuzduran.platform.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** A new office and its first admin, who gets a one-time password to hand over. */
public record CreateOfficeRequest(@NotNull @Valid OfficeRequest office, @NotBlank @Email @Size(max = 254) String adminEmail,
		@NotBlank @Size(max = 120) String adminName) {
}
