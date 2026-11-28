package tr.com.yavuzduran.auth;

import java.util.UUID;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import tr.com.yavuzduran.user.Role;

/** The authenticated user, taken from the access token. Use it for ownership checks in services. */
public record CurrentUser(UUID userId, UUID tenantId, Role role) {

	public boolean isOfficeAdmin() {
		return role == Role.TENANT_ADMIN || role == Role.SUPER_ADMIN;
	}

	public static CurrentUser get() {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (authentication != null && authentication.getPrincipal() instanceof CurrentUser user) {
			return user;
		}
		throw new IllegalStateException("No authenticated user");
	}

}
