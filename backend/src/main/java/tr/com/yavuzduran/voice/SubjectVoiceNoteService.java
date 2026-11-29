package tr.com.yavuzduran.voice;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.common.AppProperties;
import tr.com.yavuzduran.common.BadRequestException;
import tr.com.yavuzduran.common.NotFoundException;
import tr.com.yavuzduran.interaction.TranscriptStatus;
import tr.com.yavuzduran.storage.FileStorage;
import tr.com.yavuzduran.stt.AudioTypes;
import tr.com.yavuzduran.stt.MeteredTranscriber;
import tr.com.yavuzduran.tenant.TenantJobs;
import tr.com.yavuzduran.voice.dto.VoiceNoteResponse;

/**
 * Spoken descriptions of projects, listings and inquiries (#8, #9): upload -> PENDING -> local transcription job ->
 * DONE (text appended to the record's description as a dated block) or FAILED (retry). Same flow as customer voice
 * notes (#4); the record's feature decides who may see it ({@link VoiceSubject}).
 */
@Service
public class SubjectVoiceNoteService {

	private static final Logger log = LoggerFactory.getLogger(SubjectVoiceNoteService.class);

	private static final DateTimeFormatter BLOCK_TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

	private final VoiceNoteRepository notes;

	private final Map<SubjectType, VoiceSubject> subjects = new EnumMap<>(SubjectType.class);

	private final FileStorage storage;

	private final MeteredTranscriber transcriber;

	private final TenantJobs jobs;

	private final TransactionTemplate tx;

	private final ZoneId zone;

	SubjectVoiceNoteService(VoiceNoteRepository notes, List<VoiceSubject> subjects, FileStorage storage,
			MeteredTranscriber transcriber, TenantJobs jobs, TransactionTemplate tx, AppProperties properties) {
		this.notes = notes;
		subjects.forEach(s -> this.subjects.put(s.type(), s));
		this.storage = storage;
		this.transcriber = transcriber;
		this.jobs = jobs;
		this.tx = tx;
		this.zone = properties.timezone();
	}

	public List<VoiceNoteResponse> list(CurrentUser user, SubjectType type, UUID subjectId) {
		return tx.execute(s -> {
			subject(type).checkAccess(user, subjectId);
			return notes.findBySubjectTypeAndSubjectIdOrderByCreatedAtDesc(type, subjectId)
				.stream()
				.map(VoiceNoteResponse::of)
				.toList();
		});
	}

	public VoiceNoteResponse upload(CurrentUser user, SubjectType type, UUID subjectId, String contentType, long size,
			InputStream audio) {
		String extension = AudioTypes.extension(contentType);
		AudioTypes.checkSize(size);
		return tx.execute(s -> {
			subject(type).lockForWrite(user, subjectId);
			var note = notes.save(new VoiceNote(type, subjectId, user.userId()));
			String path = storage.save("audio", note.getId() + "." + extension, audio);
			registerCleanupOnRollback(path);
			note.attachAudio(path, AudioTypes.baseType(contentType), size);
			enqueueAfterCommit(note.getId());
			return VoiceNoteResponse.of(note);
		});
	}

	public VoiceNoteResponse retry(CurrentUser user, SubjectType type, UUID subjectId, UUID id) {
		return tx.execute(s -> {
			subject(type).lockForWrite(user, subjectId);
			var note = visible(user, type, subjectId, id);
			if (!note.canRetry()) {
				throw new BadRequestException(note.hasAudio() ? "Yalnızca başarısız kayıtlar yeniden denenebilir"
						: "Ses dosyası artık yok; kayıt yeniden yazıya çevrilemez");
			}
			note.retry();
			enqueueAfterCommit(note.getId());
			return VoiceNoteResponse.of(note);
		});
	}

	public Audio audio(CurrentUser user, SubjectType type, UUID subjectId, UUID id) {
		var note = tx.execute(s -> visible(user, type, subjectId, id));
		if (note == null || !note.hasAudio()) {
			throw new NotFoundException("Ses kaydı bulunamadı");
		}
		Path file = storage.resolve(note.getAudioPath());
		if (!Files.isRegularFile(file)) {
			throw new NotFoundException("Ses kaydı bulunamadı");
		}
		return new Audio(file, note.getAudioContentType());
	}

	/**
	 * For the subject's feature when it deletes a record (inside its transaction): removes the notes, and their
	 * files after commit.
	 */
	public void deleteFor(SubjectType type, UUID subjectId) {
		var found = notes.findBySubjectTypeAndSubjectIdOrderByCreatedAtDesc(type, subjectId);
		var files = found.stream().filter(VoiceNote::hasAudio).map(VoiceNote::getAudioPath).toList();
		notes.deleteAll(found);
		if (!files.isEmpty() && TransactionSynchronizationManager.isSynchronizationActive()) {
			TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
				@Override
				public void afterCommit() {
					files.forEach(f -> {
						try {
							storage.delete(f);
						}
						catch (RuntimeException ex) {
							log.warn("Could not delete recording {}", f, ex);
						}
					});
				}
			});
		}
	}

	/** Job body; runs in the note's tenant without a user. */
	void transcribe(UUID id) {
		var note = tx.execute(s -> notes.findById(id)
			.filter(n -> n.getTranscriptStatus() == TranscriptStatus.PENDING && n.hasAudio())
			.orElse(null));
		if (note == null) {
			return;
		}
		String text;
		try {
			text = transcriber.transcribe(storage.resolve(note.getAudioPath()), note.getAudioContentType());
		}
		catch (RuntimeException ex) {
			log.warn("Transcription of voice note {} failed", id, ex);
			tx.executeWithoutResult(s -> notes.findById(id)
				.filter(n -> n.getTranscriptStatus() == TranscriptStatus.PENDING)
				.ifPresent(n -> n.transcriptionFailed(AudioTypes.userMessage(ex))));
			return;
		}
		tx.executeWithoutResult(s -> notes.findById(id).ifPresent(n -> {
			if (n.transcribed(text) && !n.getTranscript().isBlank()) {
				subject(n.getSubjectType()).appendToDescription(n.getSubjectId(), block(n.getCreatedAt(), n.getTranscript()));
			}
		}));
	}

	private String block(Instant at, String text) {
		return "[" + BLOCK_TIME.format(at.atZone(zone)) + ", Sesli anlatım] " + text;
	}

	private VoiceNote visible(CurrentUser user, SubjectType type, UUID subjectId, UUID id) {
		subject(type).checkAccess(user, subjectId);
		return notes.findById(id)
			.filter(n -> n.getSubjectType() == type && n.getSubjectId().equals(subjectId))
			.orElseThrow(() -> new NotFoundException("Kayıt bulunamadı"));
	}

	private VoiceSubject subject(SubjectType type) {
		var subject = subjects.get(type);
		if (subject == null) {
			throw new NotFoundException("Kayıt bulunamadı");
		}
		return subject;
	}

	private void enqueueAfterCommit(UUID id) {
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCommit() {
				jobs.enqueue(tenant -> new TranscribeSubjectVoiceNote(tenant, id));
			}
		});
	}

	private void registerCleanupOnRollback(String path) {
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCompletion(int status) {
				if (status == STATUS_ROLLED_BACK) {
					storage.delete(path);
				}
			}
		});
	}

	/** Old recordings of the current tenant: marks rows (committed first), then returns the files to delete. */
	List<String> expireAudio(Instant cutoff, int batch) {
		return tx.execute(s -> {
			var found = notes.findByAudioPathNotNullAndCreatedAtBeforeOrderByCreatedAt(cutoff,
					org.springframework.data.domain.Limit.of(batch));
			Instant now = Instant.now();
			return found.stream().map(n -> {
				String path = n.getAudioPath();
				n.audioDeleted(now);
				return path;
			}).toList();
		});
	}

	void deleteFile(String path) {
		storage.delete(path);
	}

	public record Audio(Path file, String contentType) {
	}

}
