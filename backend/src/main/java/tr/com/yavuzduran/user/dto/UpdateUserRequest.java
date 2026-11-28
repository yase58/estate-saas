package tr.com.yavuzduran.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import tr.com.yavuzduran.user.Role;

public record UpdateUserRequest(@NotBlank @Size(max = 120) String fullName, @NotNull Role role, boolean active) {
}
