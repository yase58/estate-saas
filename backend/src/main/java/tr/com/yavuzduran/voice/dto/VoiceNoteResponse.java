package tr.com.yavuzduran.voice.dto;

import java.time.Instant;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

import tr.com.yavuzduran.interaction.TranscriptStatus;
import tr.com.yavuzduran.voice.VoiceNote;

public record VoiceNoteResponse(UUID id, UUID authorUserId, TranscriptStatus transcriptStatus,
		@Schema(nullable = true) String transcriptError, String transcript, boolean hasAudio, Instant createdAt) {

	public static VoiceNoteResponse of(VoiceNote n) {
		return new VoiceNoteResponse(n.getId(), n.getAuthorUserId(), n.getTranscriptStatus(), n.getTranscriptError(),
				n.getTranscript(), n.hasAudio(), n.getCreatedAt());
	}

}
