package tr.com.yavuzduran.auth.dto;

import java.util.UUID;

import tr.com.yavuzduran.user.Role;

public record MeResponse(UUID id, String email, String fullName, Role role, UUID officeId, String officeName) {
}
