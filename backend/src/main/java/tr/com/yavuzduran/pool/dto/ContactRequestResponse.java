package tr.com.yavuzduran.pool.dto;

import java.time.Instant;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * @param incoming   true when another office asks the caller's office
 * @param subjectId  for incoming requests the caller's own listing or inquiry; for outgoing the pooled record
 * @param responder* set once the holding office accepted
 */
public record ContactRequestResponse(UUID id, boolean incoming, String subjectType, UUID subjectId,
		String subjectTitle, String message, String status, String requesterName, String requesterEmail,
		String requesterOffice, @Schema(nullable = true) String responderName,
		@Schema(nullable = true) String responderEmail, @Schema(nullable = true) String responderOffice,
		@Schema(nullable = true) String responseNote, Instant createdAt, @Schema(nullable = true) Instant respondedAt) {
}
