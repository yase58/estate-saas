package tr.com.yavuzduran.platform;

import java.security.SecureRandom;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import tr.com.yavuzduran.auth.AuthService;
import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.common.BadRequestException;
import tr.com.yavuzduran.common.NotFoundException;
import tr.com.yavuzduran.platform.dto.CreateOfficeRequest;
import tr.com.yavuzduran.platform.dto.InviteRequest;
import tr.com.yavuzduran.platform.dto.InvitedUserResponse;
import tr.com.yavuzduran.platform.dto.OfficeRequest;
import tr.com.yavuzduran.platform.dto.OfficeResponse;
import tr.com.yavuzduran.storage.FileStorage;
import tr.com.yavuzduran.tenant.TenantContext;
import tr.com.yavuzduran.tenant.TenantService;
import tr.com.yavuzduran.user.Role;
import tr.com.yavuzduran.user.UserService;
import tr.com.yavuzduran.user.dto.UserResponse;

/**
 * The platform operator's office administration (#15). Lists offices through a SECURITY DEFINER function that
 * returns settings and counts only; everything else runs inside the target office's tenant context and touches
 * only the office row and its user accounts, never customers, notes or files.
 */
@Service
class PlatformService {

	private static final SecureRandom RANDOM = new SecureRandom();

	private static final String PASSWORD_CHARS = "abcdefghjkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789";

	private final JdbcTemplate jdbc;

	private final TenantService tenants;

	private final UserService users;

	private final AuthService auth;

	private final FileStorage storage;

	private final TransactionTemplate tx;

	private final tr.com.yavuzduran.stt.MeteredTranscriber transcriber;

	private final tr.com.yavuzduran.tenant.TenantStatus status;

	private final tr.com.yavuzduran.audit.AuditService audit;

	PlatformService(JdbcTemplate jdbc, TenantService tenants, UserService users, AuthService auth, FileStorage storage,
			TransactionTemplate tx, tr.com.yavuzduran.stt.MeteredTranscriber transcriber,
			tr.com.yavuzduran.tenant.TenantStatus status, tr.com.yavuzduran.audit.AuditService audit) {
		this.audit = audit;
		this.transcriber = transcriber;
		this.status = status;
		this.jdbc = jdbc;
		this.tenants = tenants;
		this.users = users;
		this.auth = auth;
		this.storage = storage;
		this.tx = tx;
	}

	List<OfficeResponse> offices() {
		return query("select * from platform_tenants()");
	}

	private OfficeResponse office(UUID id) {
		return query("select * from platform_tenants() where id = ?", id).stream()
			.findFirst()
			.orElseThrow(() -> new NotFoundException("Ofis bulunamadı"));
	}

	private List<OfficeResponse> query(String sql, Object... args) {
		return jdbc.query(sql, (rs, i) -> {
			UUID id = rs.getObject("id", UUID.class);
			return new OfficeResponse(id, rs.getString("name"), rs.getBoolean("active"), rs.getString("plan"),
					(Integer) rs.getObject("max_users"), (Integer) rs.getObject("max_storage_mb"),
					(Integer) rs.getObject("max_stt_minutes"), rs.getTimestamp("created_at").toInstant(),
					rs.getLong("active_users"), (rs.getLong("stt_seconds_this_month") + 59) / 60,
					(storage.usedBytes(id) + 1024 * 1024 - 1) / (1024 * 1024));
		}, args);
	}

	/** The caller's own office, from RLS-scoped reads only (no cross-office function). */
	OfficeResponse ownOffice(UUID tenantId) {
		var t = tenants.current();
		return new OfficeResponse(t.getId(), t.getName(), t.isActive(), t.getPlan(), t.getMaxUsers(),
				t.getMaxStorageMb(), t.getMaxSttMinutes(), t.getCreatedAt(), users.countActive(),
				(transcriber.secondsThisMonth() + 59) / 60, (storage.usedBytes(tenantId) + 1024 * 1024 - 1) / (1024 * 1024));
	}

	/** The target must be a customer office: the platform office is not administered through this API. */
	private void requireCustomerOffice() {
		if (tenants.current().isPlatform()) {
			throw new NotFoundException("Ofis bulunamadı");
		}
	}

	InvitedUserResponse create(CreateOfficeRequest request) {
		UUID id = TenantService.newTenantId();
		String password = temporaryPassword();
		var admin = TenantContext.call(id, () -> tx.execute(s -> {
			OfficeRequest o = request.office();
			tenants.create(id, o.name().strip())
				.configure(o.name().strip(), o.active(), o.plan(), o.maxUsers(), o.maxStorageMb(), o.maxSttMinutes());
			var firstAdmin = UserResponse.of(users.create(request.adminEmail(), request.adminName().strip(),
					Role.TENANT_ADMIN, password));
			audit.recordOperator(tr.com.yavuzduran.audit.AuditAction.OFFICE_CHANGED, null, null,
					"Ofis oluşturuldu, paket " + o.plan());
			audit.recordOperator(tr.com.yavuzduran.audit.AuditAction.USER_CREATED, "USER", firstAdmin.id(),
					firstAdmin.fullName() + ", " + firstAdmin.role());
			return firstAdmin;
		}));
		return new InvitedUserResponse(admin, password);
	}

	OfficeResponse update(CurrentUser operator, UUID id, OfficeRequest o) {
		if (id.equals(operator.tenantId()) && !o.active()) {
			throw new BadRequestException("Platform yöneticisinin kendi ofisi kapatılamaz");
		}
		TenantContext.run(id, () -> tx.executeWithoutResult(s -> {
			requireCustomerOffice();
			var tenant = tenants.current();
			boolean deactivated = tenant.isActive() && !o.active();
			tenant.configure(o.name().strip(), o.active(), o.plan(), o.maxUsers(), o.maxStorageMb(), o.maxSttMinutes());
			audit.recordOperator(tr.com.yavuzduran.audit.AuditAction.OFFICE_CHANGED, null, null,
					"Paket " + o.plan() + (o.active() ? "" : ", ofis kapatıldı"));
			if (deactivated) {
				// logged-in users are out at their next token refresh at the latest
				auth.revokeAllSessionsOfCurrentOffice();
			}
		}));
		status.evict(id);
		return office(id);
	}

	List<UserResponse> users(UUID officeId) {
		return TenantContext.call(officeId, () -> tx.execute(s -> {
			requireCustomerOffice();
			return users.list().stream().map(UserResponse::of).toList();
		}));
	}

	InvitedUserResponse invite(UUID officeId, InviteRequest request) {
		String password = temporaryPassword();
		var user = TenantContext.call(officeId, () -> tx.execute(s -> {
			requireCustomerOffice();
			var created = UserResponse.of(users.create(request.email(), request.fullName().strip(), request.role(), password));
			audit.recordOperator(tr.com.yavuzduran.audit.AuditAction.USER_CREATED, "USER", created.id(),
					created.fullName() + ", " + created.role());
			return created;
		}));
		return new InvitedUserResponse(user, password);
	}

	UserResponse updateUser(UUID officeId, UUID userId, String fullName, Role role, boolean active) {
		return TenantContext.call(officeId,
				() -> tx.execute(s -> {
					requireCustomerOffice();
					var updated = UserResponse.of(users.update(userId, fullName.strip(), role, active));
					audit.recordOperator(tr.com.yavuzduran.audit.AuditAction.USER_CHANGED, "USER", userId,
							updated.fullName() + ", " + updated.role() + (updated.active() ? "" : ", pasif"));
					return updated;
				}));
	}

	InvitedUserResponse resetPassword(UUID officeId, UUID userId) {
		String password = temporaryPassword();
		return TenantContext.call(officeId, () -> tx.execute(s -> {
			requireCustomerOffice();
			users.resetPassword(userId, password);
			audit.recordOperator(tr.com.yavuzduran.audit.AuditAction.PASSWORD_RESET, "USER", userId,
					users.get(userId).getFullName());
			return new InvitedUserResponse(UserResponse.of(users.get(userId)), password);
		}));
	}

	private static String temporaryPassword() {
		var sb = new StringBuilder();
		for (int i = 0; i < 12; i++) {
			sb.append(PASSWORD_CHARS.charAt(RANDOM.nextInt(PASSWORD_CHARS.length())));
		}
		return sb.toString();
	}

}
