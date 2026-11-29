package tr.com.yavuzduran.audit;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tr.com.yavuzduran.audit.dto.AuditEventResponse;
import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.common.Ids;
import tr.com.yavuzduran.common.NotFoundException;
import tr.com.yavuzduran.tenant.TenantContext;
import tr.com.yavuzduran.user.Role;
import tr.com.yavuzduran.user.UserService;

/**
 * Append-only audit log of the current office (#19). Entries join the caller's transaction where there is one
 * (a rolled-back change leaves no entry); only office admins read them.
 */
@Service
public class AuditService {

	/** How the platform operator appears in an office's log: by role, never as a hidden name. */
	public static final String OPERATOR_LABEL = "Platform yöneticisi";

	private final JdbcTemplate jdbc;

	private final UserService users;

	AuditService(JdbcTemplate jdbc, UserService users) {
		this.jdbc = jdbc;
		this.users = users;
	}

	/** An action of a user of this office. */
	public void record(CurrentUser user, AuditAction action, String subjectType, UUID subjectId, String detail) {
		String label = user.role() == Role.SUPER_ADMIN ? OPERATOR_LABEL
				: users.findForAuth(user.userId()).map(u -> u.getFullName() + " (" + u.getEmail() + ")").orElse("?");
		insert(user.role() == Role.SUPER_ADMIN ? null : user.userId(), label, action, subjectType, subjectId, detail);
	}

	/** An action of the platform operator inside this office (runs in the office's tenant context). */
	public void recordOperator(AuditAction action, String subjectType, UUID subjectId, String detail) {
		insert(null, OPERATOR_LABEL, action, subjectType, subjectId, detail);
	}

	private void insert(UUID actor, String label, AuditAction action, String subjectType, UUID subjectId,
			String detail) {
		jdbc.update("insert into audit_events (id, tenant_id, actor_user_id, actor_label, action, subject_type, "
				+ "subject_id, detail) values (?, ?, ?, ?, ?, ?, ?, ?)", Ids.newId(), TenantContext.require(), actor,
				label, action.name(), subjectType, subjectId, detail == null ? "" : detail);
	}

	@Transactional(readOnly = true)
	public List<AuditEventResponse> list(CurrentUser user, AuditAction action, Instant before) {
		if (!user.isOfficeAdmin()) {
			throw new NotFoundException("Bulunamadı");
		}
		return jdbc.query("select * from audit_events where tenant_id = ? and (?::text is null or action = ?) "
				+ "and created_at < ? order by created_at desc, id desc limit 200",
				(rs, i) -> new AuditEventResponse(rs.getObject("id", UUID.class), rs.getString("actor_label"),
						AuditAction.valueOf(rs.getString("action")), rs.getString("subject_type"),
						rs.getObject("subject_id", UUID.class), rs.getString("detail"),
						rs.getTimestamp("created_at").toInstant()),
				TenantContext.require(), action == null ? null : action.name(), action == null ? null : action.name(),
				java.sql.Timestamp.from(before == null ? Instant.now().plusSeconds(60) : before));
	}

}
