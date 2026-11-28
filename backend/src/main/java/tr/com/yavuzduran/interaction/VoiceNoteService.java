package tr.com.yavuzduran.interaction;

import java.io.InputStream;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.common.BadRequestException;
import tr.com.yavuzduran.common.NotFoundException;
import tr.com.yavuzduran.customer.CustomerService;
import tr.com.yavuzduran.storage.FileStorage;
import tr.com.yavuzduran.stt.SpeechToText;
import tr.com.yavuzduran.tenant.TenantJobs;

/**
 * Voice notes (#4): upload -> PENDING -> local transcription job -> DONE (text appended to the description) or
 * FAILED (the agent can retry). The recording stays playable until the retention job removes it.
 */
@Service
public class VoiceNoteService {

	private static final Logger log = LoggerFactory.getLogger(VoiceNoteService.class);

	static final long MAX_BYTES = 50L * 1024 * 1024;

	/** Accepted recording types (base type, without codec parameters) and their file extensions. */
	private static final Map<String, String> TYPES = Map.of("audio/webm", "webm", "video/webm", "webm", "audio/ogg",
			"ogg", "audio/mp4", "m4a", "audio/x-m4a", "m4a", "audio/aac", "aac", "audio/mpeg", "mp3", "audio/wav",
			"wav", "audio/x-wav", "wav");

	private final InteractionRepository interactions;

	private final CustomerService customers;

	private final FileStorage storage;

	private final SpeechToText speechToText;

	private final TenantJobs jobs;

	private final DescriptionBlocks blocks;

	private final TransactionTemplate tx;

	VoiceNoteService(InteractionRepository interactions, CustomerService customers, FileStorage storage,
			SpeechToText speechToText, TenantJobs jobs, DescriptionBlocks blocks, TransactionTemplate tx) {
		this.interactions = interactions;
		this.customers = customers;
		this.storage = storage;
		this.speechToText = speechToText;
		this.jobs = jobs;
		this.blocks = blocks;
		this.tx = tx;
	}

	public Interaction upload(CurrentUser user, UUID customerId, String contentType, long size, InputStream audio) {
		String extension = extension(contentType);
		if (size <= 0 || size > MAX_BYTES) {
			throw new BadRequestException("Ses kaydı boş ya da çok büyük (en fazla 50 MB)");
		}
		return tx.execute(s -> {
			customers.get(user, customerId);
			Instant now = Instant.now();
			var note = interactions.save(Interaction.voice(customerId, user.userId(), now));
			String path = storage.save("audio", note.getId() + "." + extension, audio);
			registerCleanupOnRollback(path);
			note.attachAudio(path, baseType(contentType), size);
			customers.touchContact(user, customerId, now);
			enqueueAfterCommit(note.getId());
			return note;
		});
	}

	public Interaction retry(CurrentUser user, UUID customerId, UUID id) {
		return tx.execute(s -> {
			var note = visibleVoiceNote(user, customerId, id);
			if (note.getTranscriptStatus() != TranscriptStatus.FAILED) {
				throw new BadRequestException("Yalnızca başarısız olan kayıtlar yeniden denenebilir");
			}
			if (!note.hasAudio()) {
				throw new BadRequestException("Ses dosyası artık yok; kayıt yeniden yazıya çevrilemez");
			}
			note.retryTranscription();
			enqueueAfterCommit(note.getId());
			return note;
		});
	}

	/** The recording of a note the caller may see. */
	public Audio audio(CurrentUser user, UUID customerId, UUID id) {
		var note = tx.execute(s -> visibleVoiceNote(user, customerId, id));
		if (note == null || !note.hasAudio()) {
			throw new NotFoundException("Ses kaydı bulunamadı");
		}
		return new Audio(storage.resolve(note.getAudioPath()), note.getAudioContentType());
	}

	/** Job body; runs in the note's tenant (TenantJobHandler) without a user. */
	void transcribe(UUID interactionId) {
		var note = tx.execute(s -> interactions.findById(interactionId)
			.filter(i -> i.getTranscriptStatus() == TranscriptStatus.PENDING && i.hasAudio())
			.orElse(null));
		if (note == null) {
			return;
		}
		Path file = storage.resolve(note.getAudioPath());
		String text;
		try {
			text = speechToText.transcribe(file);
		}
		catch (RuntimeException ex) {
			log.warn("Transcription of {} failed", interactionId, ex);
			tx.executeWithoutResult(s -> interactions.findById(interactionId)
				.ifPresent(i -> i.transcriptionFailed(shorten(ex.getMessage()))));
			return;
		}
		tx.executeWithoutResult(s -> interactions.findById(interactionId).ifPresent(i -> {
			i.transcribed(text);
			if (!text.isBlank()) {
				customers.appendToDescription(i.getCustomerId(),
						blocks.block(InteractionSource.VOICE, i.getOccurredAt(), text));
			}
		}));
	}

	private Interaction visibleVoiceNote(CurrentUser user, UUID customerId, UUID id) {
		customers.get(user, customerId);
		return interactions.findById(id)
			.filter(i -> i.getCustomerId().equals(customerId) && i.getSource() == InteractionSource.VOICE)
			.orElseThrow(() -> new NotFoundException("Kayıt bulunamadı"));
	}

	private void enqueueAfterCommit(UUID interactionId) {
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCommit() {
				jobs.enqueue(tenant -> new TranscribeVoiceNote(tenant, interactionId));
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

	private static String extension(String contentType) {
		String ext = contentType == null ? null : TYPES.get(baseType(contentType));
		if (ext == null) {
			throw new BadRequestException("Desteklenmeyen ses biçimi: " + contentType);
		}
		return ext;
	}

	private static String baseType(String contentType) {
		return contentType.split(";", 2)[0].trim().toLowerCase(java.util.Locale.ROOT);
	}

	private static String shorten(String message) {
		if (message == null) {
			return "Bilinmeyen hata";
		}
		return message.length() > 500 ? message.substring(0, 500) : message;
	}

	public record Audio(Path file, String contentType) {
	}

}
