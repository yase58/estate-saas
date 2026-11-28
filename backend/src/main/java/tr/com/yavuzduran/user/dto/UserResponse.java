package tr.com.yavuzduran.user.dto;

import java.util.UUID;

import tr.com.yavuzduran.user.Role;
import tr.com.yavuzduran.user.User;

public record UserResponse(UUID id, String email, String fullName, Role role, boolean active) {

	public static UserResponse of(User user) {
		return new UserResponse(user.getId(), user.getEmail(), user.getFullName(), user.getRole(), user.isActive());
	}

}
