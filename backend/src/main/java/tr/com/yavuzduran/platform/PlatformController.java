package tr.com.yavuzduran.platform;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.platform.dto.CreateOfficeRequest;
import tr.com.yavuzduran.platform.dto.InviteRequest;
import tr.com.yavuzduran.platform.dto.InvitedUserResponse;
import tr.com.yavuzduran.platform.dto.OfficeRequest;
import tr.com.yavuzduran.platform.dto.OfficeResponse;
import tr.com.yavuzduran.user.dto.UpdateUserRequest;
import tr.com.yavuzduran.user.dto.UserResponse;

/** Office administration for the platform operator only (#15). */
@RestController
@RequestMapping("/platform/offices")
@PreAuthorize("hasRole('SUPER_ADMIN')")
class PlatformController {

	private final PlatformService platform;

	PlatformController(PlatformService platform) {
		this.platform = platform;
	}

	@GetMapping
	List<OfficeResponse> offices() {
		return platform.offices();
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	InvitedUserResponse create(@Valid @RequestBody CreateOfficeRequest request) {
		return platform.create(request);
	}

	@PutMapping("/{id}")
	OfficeResponse update(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
			@Valid @RequestBody OfficeRequest request) {
		return platform.update(user, id, request);
	}

	@GetMapping("/{id}/users")
	List<UserResponse> users(@PathVariable UUID id) {
		return platform.users(id);
	}

	@PostMapping("/{id}/users")
	@ResponseStatus(HttpStatus.CREATED)
	InvitedUserResponse invite(@PathVariable UUID id, @Valid @RequestBody InviteRequest request) {
		return platform.invite(id, request);
	}

	@PutMapping("/{id}/users/{userId}")
	UserResponse updateUser(@PathVariable UUID id, @PathVariable UUID userId,
			@Valid @RequestBody UpdateUserRequest request) {
		return platform.updateUser(id, userId, request.fullName(), request.role(), request.active());
	}

	@PostMapping("/{id}/users/{userId}/password")
	InvitedUserResponse resetPassword(@PathVariable UUID id, @PathVariable UUID userId) {
		return platform.resetPassword(id, userId);
	}

}
