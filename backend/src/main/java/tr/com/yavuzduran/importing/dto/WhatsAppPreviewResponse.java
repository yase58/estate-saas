package tr.com.yavuzduran.importing.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * What a chat export contains and which customers it may belong to.
 *
 * @param title      the contact's name taken from the file name, if any
 * @param candidates customers the caller sees whose phone or name matches a participant, best first
 */
public record WhatsAppPreviewResponse(@Schema(nullable = true) String title, int messageCount, int voiceMessageCount,
		@Schema(nullable = true) Instant firstAt, @Schema(nullable = true) Instant lastAt, List<Participant> participants,
		List<Candidate> candidates) {

	public record Participant(String name, int messageCount) {
	}

	/** @param matchedBy PHONE or NAME */
	public record Candidate(UUID customerId, String fullName, @Schema(nullable = true) String phone,
			String matchedBy) {
	}

}
