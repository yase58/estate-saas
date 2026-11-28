package tr.com.yavuzduran.interaction;

import java.util.UUID;

import tr.com.yavuzduran.tenant.TenantJobRequest;

/** Background job: transcribe one voice note of one office. */
public record TranscribeVoiceNote(UUID tenantId, UUID interactionId) implements TenantJobRequest {

	@Override
	public Class<TranscribeVoiceNoteHandler> getJobRequestHandler() {
		return TranscribeVoiceNoteHandler.class;
	}

}
