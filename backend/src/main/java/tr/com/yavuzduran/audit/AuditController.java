package tr.com.yavuzduran.audit;

import java.time.Instant;
import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import tr.com.yavuzduran.audit.dto.AuditEventResponse;
import tr.com.yavuzduran.auth.CurrentUser;

@RestController
class AuditController {

	private final AuditService audit;

	AuditController(AuditService audit) {
		this.audit = audit;
	}

	/** The office's audit log, newest first, 200 at a time (office admins only). */
	@GetMapping("/audit")
	List<AuditEventResponse> list(@AuthenticationPrincipal CurrentUser user,
			@RequestParam(required = false) AuditAction action, @RequestParam(required = false) Instant before) {
		return audit.list(user, action, before);
	}

}
