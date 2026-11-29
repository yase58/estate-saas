package tr.com.yavuzduran.user;

import tr.com.yavuzduran.audit.AuditAction;
import tr.com.yavuzduran.auth.CurrentUser;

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

import tr.com.yavuzduran.user.dto.CreateUserRequest;
import tr.com.yavuzduran.user.dto.ResetPasswordRequest;
import tr.com.yavuzduran.user.dto.UpdateUserRequest;
import tr.com.yavuzduran.user.dto.UserResponse;

/** Office user management; only the office admin may use it (no public sign-up, ADR-0006). */
@RestController
@RequestMapping("/users")
@PreAuthorize("hasRole('TENANT_ADMIN')")
class UserController {

	private final UserService users;

	private final tr.com.yavuzduran.audit.AuditService audit;

	private final org.springframework.transaction.support.TransactionTemplate tx;

	UserController(UserService users, tr.com.yavuzduran.audit.AuditService audit,
			org.springframework.transaction.support.TransactionTemplate tx) {
		this.users = users;
		this.audit = audit;
		this.tx = tx;
	}

	@GetMapping
	List<UserResponse> list() {
		return users.list().stream().map(UserResponse::of).toList();
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	UserResponse create(@AuthenticationPrincipal CurrentUser me, @Valid @RequestBody CreateUserRequest request) {
		// the change and its audit entry commit together
		return tx.execute(s -> {
			var created = UserResponse.of(users.create(request.email(), request.fullName(), request.role(), request.password()));
			audit.record(me, AuditAction.USER_CREATED, "USER", created.id(), created.fullName() + ", " + created.role());
			return created;
		});
	}

	@PutMapping("/{id}")
	UserResponse update(@AuthenticationPrincipal CurrentUser me, @PathVariable UUID id,
			@Valid @RequestBody UpdateUserRequest request) {
		return tx.execute(s -> {
			var updated = UserResponse.of(users.update(id, request.fullName(), request.role(), request.active()));
			audit.record(me, AuditAction.USER_CHANGED, "USER", id,
					updated.fullName() + ", " + updated.role() + (updated.active() ? "" : ", pasif"));
			return updated;
		});
	}

	@PostMapping("/{id}/password")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void resetPassword(@AuthenticationPrincipal CurrentUser me, @PathVariable UUID id,
			@Valid @RequestBody ResetPasswordRequest request) {
		tx.executeWithoutResult(s -> {
			users.resetPassword(id, request.password());
			audit.record(me, AuditAction.PASSWORD_RESET, "USER", id, users.get(id).getFullName());
		});
	}

}
