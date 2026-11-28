package tr.com.yavuzduran.voice;

import java.util.UUID;

import tr.com.yavuzduran.tenant.TenantJobRequest;

/** Background job: transcribe one spoken description of one office. */
public record TranscribeSubjectVoiceNote(UUID tenantId, UUID voiceNoteId) implements TenantJobRequest {

	@Override
	public Class<TranscribeSubjectVoiceNoteHandler> getJobRequestHandler() {
		return TranscribeSubjectVoiceNoteHandler.class;
	}

}
