package tr.com.yavuzduran.interaction;

import org.springframework.stereotype.Component;

import tr.com.yavuzduran.tenant.TenantJobHandler;

@Component
public class TranscribeVoiceNoteHandler extends TenantJobHandler<TranscribeVoiceNote> {

	private final VoiceNoteService voiceNotes;

	TranscribeVoiceNoteHandler(VoiceNoteService voiceNotes) {
		this.voiceNotes = voiceNotes;
	}

	@Override
	protected void handle(TranscribeVoiceNote job) {
		voiceNotes.transcribe(job.interactionId());
	}

}
