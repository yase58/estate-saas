package tr.com.yavuzduran.interaction;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import tr.com.yavuzduran.tenant.TenantEntity;

/** One entry of a customer's chronological history. */
@Entity
@Table(name = "interactions")
public class Interaction extends TenantEntity {

	@Column(name = "customer_id", nullable = false, updatable = false)
	private UUID customerId;

	@Column(name = "author_user_id", nullable = false, updatable = false)
	private UUID authorUserId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false)
	private InteractionSource source;

	@Column(nullable = false)
	private String body;

	@Column(name = "occurred_at", nullable = false)
	private Instant occurredAt;

	@Enumerated(EnumType.STRING)
	@Column(name = "transcript_status")
	private TranscriptStatus transcriptStatus;

	@Column(name = "transcript_error")
	private String transcriptError;

	@Column(name = "original_body")
	private String originalBody;

	@Column(name = "audio_path")
	private String audioPath;

	@Column(name = "audio_content_type")
	private String audioContentType;

	@Column(name = "audio_size")
	private Long audioSize;

	@Column(name = "audio_deleted_at")
	private Instant audioDeletedAt;

	@Column(name = "external_sender", updatable = false)
	private String externalSender;

	@Column(name = "external_key", updatable = false)
	private String externalKey;

	protected Interaction() {
	}

	public Interaction(UUID customerId, UUID authorUserId, InteractionSource source, String body, Instant occurredAt) {
		this.customerId = customerId;
		this.authorUserId = authorUserId;
		this.source = source;
		this.body = body;
		this.occurredAt = occurredAt;
	}

	public UUID getCustomerId() {
		return customerId;
	}

	public UUID getAuthorUserId() {
		return authorUserId;
	}

	public InteractionSource getSource() {
		return source;
	}

	public String getBody() {
		return body;
	}

	public Instant getOccurredAt() {
		return occurredAt;
	}

	/** A voice note waiting for its transcript. */
	public static Interaction voice(UUID customerId, UUID authorUserId, Instant occurredAt) {
		var interaction = new Interaction(customerId, authorUserId, InteractionSource.VOICE, "", occurredAt);
		interaction.transcriptStatus = TranscriptStatus.PENDING;
		return interaction;
	}

	/** A message from an imported chat; a voice message waits for its transcript. */
	static Interaction imported(UUID customerId, UUID authorUserId, InteractionSource source, String body,
			Instant occurredAt, String sender, String key, boolean voice) {
		var interaction = new Interaction(customerId, authorUserId, source, voice ? "" : body, occurredAt);
		interaction.externalSender = sender;
		interaction.externalKey = key;
		if (voice) {
			interaction.transcriptStatus = TranscriptStatus.PENDING;
		}
		return interaction;
	}

	public String getExternalSender() {
		return externalSender;
	}

	public String getExternalKey() {
		return externalKey;
	}

	public TranscriptStatus getTranscriptStatus() {
		return transcriptStatus;
	}

	public String getTranscriptError() {
		return transcriptError;
	}

	public String getOriginalBody() {
		return originalBody;
	}

	public String getAudioPath() {
		return audioPath;
	}

	public String getAudioContentType() {
		return audioContentType;
	}

	public Long getAudioSize() {
		return audioSize;
	}

	public Instant getAudioDeletedAt() {
		return audioDeletedAt;
	}

	public boolean hasAudio() {
		return audioPath != null;
	}

	public void attachAudio(String path, String contentType, long size) {
		this.audioPath = path;
		this.audioContentType = contentType;
		this.audioSize = size;
	}

	public void audioDeleted(Instant at) {
		this.audioPath = null;
		this.audioDeletedAt = at;
	}

	/**
	 * Stores the machine transcript. Refused unless the note is still waiting with an empty body, so a late or
	 * duplicate job never overwrites text (CLAUDE.md rule 5).
	 *
	 * @return whether the transcript was stored
	 */
	public boolean transcribed(String text) {
		if (transcriptStatus != TranscriptStatus.PENDING || !body.isBlank()) {
			return false;
		}
		this.body = text;
		this.transcriptStatus = TranscriptStatus.DONE;
		this.transcriptError = null;
		return true;
	}

	/** The agent typed the text of a failed voice note themselves. */
	public void writtenByHand() {
		this.transcriptStatus = TranscriptStatus.DONE;
		this.transcriptError = null;
	}

	/** Retrying only makes sense while nobody has written the text yet. */
	public boolean canRetryTranscription() {
		return transcriptStatus == TranscriptStatus.FAILED && body.isBlank() && originalBody == null && hasAudio();
	}

	public void transcriptionFailed(String error) {
		this.transcriptStatus = TranscriptStatus.FAILED;
		this.transcriptError = error;
	}

	public void retryTranscription() {
		this.transcriptStatus = TranscriptStatus.PENDING;
		this.transcriptError = null;
	}

	/** Replaces the text; for a voice note the first machine transcript is kept in {@code originalBody}. */
	public void correct(String body) {
		if (source == InteractionSource.VOICE && originalBody == null) {
			originalBody = this.body;
		}
		this.body = body;
	}

}
