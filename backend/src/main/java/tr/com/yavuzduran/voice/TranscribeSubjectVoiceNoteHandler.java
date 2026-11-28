package tr.com.yavuzduran.voice;

import org.springframework.stereotype.Component;

import tr.com.yavuzduran.tenant.TenantJobHandler;

@Component
public class TranscribeSubjectVoiceNoteHandler extends TenantJobHandler<TranscribeSubjectVoiceNote> {

	private final SubjectVoiceNoteService voiceNotes;

	TranscribeSubjectVoiceNoteHandler(SubjectVoiceNoteService voiceNotes) {
		this.voiceNotes = voiceNotes;
	}

	@Override
	protected void handle(TranscribeSubjectVoiceNote job) {
		voiceNotes.transcribe(job.voiceNoteId());
	}

}
