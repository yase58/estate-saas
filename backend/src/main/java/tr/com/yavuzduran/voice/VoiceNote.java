package tr.com.yavuzduran.voice;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import tr.com.yavuzduran.interaction.TranscriptStatus;
import tr.com.yavuzduran.tenant.TenantEntity;

/** A recording about a project, listing or inquiry and its local transcript. */
@Entity
@Table(name = "voice_notes")
public class VoiceNote extends TenantEntity {

	@Enumerated(EnumType.STRING)
	@Column(name = "subject_type", nullable = false, updatable = false)
	private SubjectType subjectType;

	@Column(name = "subject_id", nullable = false, updatable = false)
	private UUID subjectId;

	@Column(name = "author_user_id", nullable = false, updatable = false)
	private UUID authorUserId;

	@Enumerated(EnumType.STRING)
	@Column(name = "transcript_status", nullable = false)
	private TranscriptStatus transcriptStatus = TranscriptStatus.PENDING;

	@Column(name = "transcript_error")
	private String transcriptError;

	@Column(nullable = false)
	private String transcript = "";

	@Column(name = "audio_path")
	private String audioPath;

	@Column(name = "audio_content_type")
	private String audioContentType;

	@Column(name = "audio_size")
	private Long audioSize;

	@Column(name = "audio_deleted_at")
	private Instant audioDeletedAt;

	protected VoiceNote() {
	}

	VoiceNote(SubjectType subjectType, UUID subjectId, UUID authorUserId) {
		this.subjectType = subjectType;
		this.subjectId = subjectId;
		this.authorUserId = authorUserId;
	}

	public SubjectType getSubjectType() {
		return subjectType;
	}

	public UUID getSubjectId() {
		return subjectId;
	}

	public UUID getAuthorUserId() {
		return authorUserId;
	}

	public TranscriptStatus getTranscriptStatus() {
		return transcriptStatus;
	}

	public String getTranscriptError() {
		return transcriptError;
	}

	public String getTranscript() {
		return transcript;
	}

	public String getAudioPath() {
		return audioPath;
	}

	public String getAudioContentType() {
		return audioContentType;
	}

	public boolean hasAudio() {
		return audioPath != null;
	}

	void attachAudio(String path, String contentType, long size) {
		this.audioPath = path;
		this.audioContentType = contentType;
		this.audioSize = size;
	}

	void audioDeleted(Instant at) {
		this.audioPath = null;
		this.audioDeletedAt = at;
	}

	/** Stores the transcript once; false if the note was not waiting for one. */
	boolean transcribed(String text) {
		if (transcriptStatus != TranscriptStatus.PENDING) {
			return false;
		}
		this.transcript = text == null ? "" : text.strip();
		this.transcriptStatus = TranscriptStatus.DONE;
		this.transcriptError = null;
		return true;
	}

	void transcriptionFailed(String error) {
		this.transcriptStatus = TranscriptStatus.FAILED;
		this.transcriptError = error;
	}

	boolean canRetry() {
		return transcriptStatus == TranscriptStatus.FAILED && hasAudio();
	}

	void retry() {
		this.transcriptStatus = TranscriptStatus.PENDING;
		this.transcriptError = null;
	}

}
