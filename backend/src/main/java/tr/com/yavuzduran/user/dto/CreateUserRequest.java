package tr.com.yavuzduran.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import tr.com.yavuzduran.user.Role;

public record CreateUserRequest(
		@NotBlank @Email @Size(max = 254) String email,
		@NotBlank @Size(max = 120) String fullName,
		@NotNull Role role,
		@NotBlank @Size(min = 8, max = 128) String password) {
}
