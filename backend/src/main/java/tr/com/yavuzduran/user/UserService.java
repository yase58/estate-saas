package tr.com.yavuzduran.user;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tr.com.yavuzduran.common.BadRequestException;
import tr.com.yavuzduran.common.ConflictException;
import tr.com.yavuzduran.common.NotFoundException;

/**
 * Users of the current office. Every method runs inside the caller's tenant context. Platform operators
 * ({@code SUPER_ADMIN}) are invisible to and unmanageable by office admins.
 */
@Service
public class UserService {

	private final UserRepository users;

	private final PasswordEncoder passwordEncoder;

	private final ApplicationEventPublisher events;

	private final tr.com.yavuzduran.tenant.TenantService tenants;

	UserService(UserRepository users, PasswordEncoder passwordEncoder, ApplicationEventPublisher events,
			tr.com.yavuzduran.tenant.TenantService tenants) {
		this.users = users;
		this.tenants = tenants;
		this.passwordEncoder = passwordEncoder;
		this.events = events;
	}

	@Transactional(readOnly = true)
	public List<User> list() {
		return users.findAllByRoleNotOrderByFullNameAsc(Role.SUPER_ADMIN);
	}

	/** Any user of the office, including platform operators; for authentication only. */
	@Transactional(readOnly = true)
	public Optional<User> findForAuth(UUID id) {
		return users.findById(id);
	}

	/** A user an office admin may see and manage. */
	@Transactional(readOnly = true)
	public Optional<User> find(UUID id) {
		return users.findById(id).filter(u -> u.getRole() != Role.SUPER_ADMIN);
	}

	@Transactional(readOnly = true)
	public User get(UUID id) {
		return find(id).orElseThrow(() -> new NotFoundException("Kullanıcı bulunamadı"));
	}

	/** The platform operator account (start-up only); never visible to the office it lives in. */
	@Transactional
	public User createPlatformAdmin(String email, String fullName, String rawPassword) {
		return users.saveAndFlush(new User(email, passwordEncoder.encode(rawPassword), fullName, Role.SUPER_ADMIN));
	}

	@Transactional
	public User create(String email, String fullName, Role role, String rawPassword) {
		if (role == Role.SUPER_ADMIN) {
			throw new BadRequestException("Bu rol ofis içinden atanamaz");
		}
		checkUserQuota();
		try {
			return users.saveAndFlush(new User(email, passwordEncoder.encode(rawPassword), fullName, role));
		}
		catch (DataIntegrityViolationException ex) {
			throw new ConflictException("Bu e-posta adresi zaten kullanılıyor");
		}
	}

	@Transactional
	public User update(UUID id, String fullName, Role role, boolean active) {
		if (role == Role.SUPER_ADMIN) {
			throw new BadRequestException("Bu rol ofis içinden atanamaz");
		}
		User user = get(id);
		boolean losesAdmin = user.getRole() == Role.TENANT_ADMIN && user.isActive()
				&& (role != Role.TENANT_ADMIN || !active);
		if (losesAdmin && users.countByRoleAndActiveTrue(Role.TENANT_ADMIN) <= 1) {
			throw new BadRequestException("Ofiste en az bir aktif ofis yöneticisi kalmalı");
		}
		if (active && !user.isActive()) {
			checkUserQuota();
		}
		boolean accessChanged = user.getRole() != role || user.isActive() != active;
		user.update(fullName, role, active);
		if (accessChanged) {
			events.publishEvent(new UserSessionsInvalidated(user.getId()));
		}
		return user;
	}

	@Transactional
	public void resetPassword(UUID id, String rawPassword) {
		get(id).changePasswordHash(passwordEncoder.encode(rawPassword));
		events.publishEvent(new UserSessionsInvalidated(id));
	}

	public String hashPassword(String rawPassword) {
		return passwordEncoder.encode(rawPassword);
	}

	public boolean passwordMatches(String rawPassword, String hash) {
		return passwordEncoder.matches(rawPassword, hash);
	}

	/** Plan limit on active users (#15); the platform operator does not count. */
	private void checkUserQuota() {
		Integer max = tenants.lockCurrent().getMaxUsers();
		if (max != null && users.countByActiveTrueAndRoleNot(Role.SUPER_ADMIN) >= max) {
			throw new BadRequestException("Paketinizdeki kullanıcı sayısı doldu (en fazla " + max + ")");
		}
	}

	/** Active users of the office (the platform operator never counts). */
	@Transactional(readOnly = true)
	public long countActive() {
		return users.countByActiveTrueAndRoleNot(Role.SUPER_ADMIN);
	}

}
