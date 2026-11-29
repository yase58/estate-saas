package tr.com.yavuzduran.audit.dto;

import java.time.Instant;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

import tr.com.yavuzduran.audit.AuditAction;

public record AuditEventResponse(UUID id, String actorLabel, AuditAction action,
		@Schema(nullable = true) String subjectType, @Schema(nullable = true) UUID subjectId, String detail,
		Instant createdAt) {
}
