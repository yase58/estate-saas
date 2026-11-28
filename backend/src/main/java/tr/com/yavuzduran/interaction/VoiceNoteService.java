package tr.com.yavuzduran.interaction;

import java.io.InputStream;
import java.nio.file.Path;
import java.time.Instant;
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
import tr.com.yavuzduran.stt.AudioTypes;
import tr.com.yavuzduran.stt.SpeechToText;
import tr.com.yavuzduran.tenant.TenantJobs;

/**
 * Voice notes (#4): upload -> PENDING -> local transcription job -> DONE (text appended to the description) or
 * FAILED (the agent can retry). The recording stays playable until the retention job removes it.
 */
@Service
public class VoiceNoteService {

	private static final Logger log = LoggerFactory.getLogger(VoiceNoteService.class);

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
		String extension = AudioTypes.extension(contentType);
		AudioTypes.checkSize(size);
		return tx.execute(s -> {
			customers.get(user, customerId);
			Instant now = Instant.now();
			var note = interactions.save(Interaction.voice(customerId, user.userId(), now));
			String path = storage.save("audio", note.getId() + "." + extension, audio);
			registerCleanupOnRollback(path);
			note.attachAudio(path, AudioTypes.baseType(contentType), size);
			customers.touchContact(user, customerId, now);
			enqueueAfterCommit(note.getId());
			return note;
		});
	}

	public Interaction retry(CurrentUser user, UUID customerId, UUID id) {
		return tx.execute(s -> {
			var note = visibleVoiceNote(user, customerId, id);
			if (!note.canRetryTranscription()) {
				throw new BadRequestException(note.hasAudio()
						? "Yalnızca başarısız ve elle yazılmamış kayıtlar yeniden denenebilir"
						: "Ses dosyası artık yok; kayıt yeniden yazıya çevrilemez");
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
		Path file = storage.resolve(note.getAudioPath());
		if (!java.nio.file.Files.isRegularFile(file)) {
			throw new NotFoundException("Ses kaydı bulunamadı");
		}
		return new Audio(file, note.getAudioContentType());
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
			text = speechToText.transcribe(file, note.getAudioContentType());
		}
		catch (RuntimeException ex) {
			// details only in the log; users see a generic reason (tool output may contain paths)
			log.warn("Transcription of {} failed", interactionId, ex);
			tx.executeWithoutResult(s -> interactions.findById(interactionId)
				.filter(i -> i.getTranscriptStatus() == TranscriptStatus.PENDING)
				.ifPresent(i -> i.transcriptionFailed(AudioTypes.userMessage(ex))));
			return;
		}
		tx.executeWithoutResult(s -> interactions.findById(interactionId).ifPresent(i -> {
			if (i.transcribed(text) && !text.isBlank()) {
				customers.appendSystemBlock(i.getCustomerId(),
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

	public record Audio(Path file, String contentType) {
	}

}
