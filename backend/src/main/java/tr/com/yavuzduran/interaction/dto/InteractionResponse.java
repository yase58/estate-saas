package tr.com.yavuzduran.interaction.dto;

import java.time.Instant;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

import tr.com.yavuzduran.interaction.Interaction;
import tr.com.yavuzduran.interaction.InteractionSource;
import tr.com.yavuzduran.interaction.TranscriptStatus;

/**
 * @param transcriptStatus only for voice notes
 * @param hasAudio         the recording can still be played (deleted after the retention period)
 * @param externalSender   who wrote an imported message (as named in the chat)
 */
public record InteractionResponse(UUID id, UUID customerId, UUID authorUserId,
		@Schema(nullable = true) String authorName, InteractionSource source, String body, Instant occurredAt,
		@Schema(nullable = true) TranscriptStatus transcriptStatus, @Schema(nullable = true) String transcriptError,
		boolean hasAudio, boolean corrected, @Schema(nullable = true) String externalSender, Instant createdAt,
		Instant updatedAt) {

	public static InteractionResponse of(Interaction i, String authorName) {
		return new InteractionResponse(i.getId(), i.getCustomerId(), i.getAuthorUserId(), authorName, i.getSource(),
				i.getBody(), i.getOccurredAt(), i.getTranscriptStatus(), i.getTranscriptError(), i.hasAudio(),
				i.getOriginalBody() != null, i.getExternalSender(), i.getCreatedAt(), i.getUpdatedAt());
	}

}
