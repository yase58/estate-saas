package tr.com.yavuzduran.interaction;

import java.io.InputStream;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.common.BadRequestException;
import tr.com.yavuzduran.common.NotFoundException;
import tr.com.yavuzduran.customer.CustomerService;
import tr.com.yavuzduran.storage.FileStorage;
import tr.com.yavuzduran.stt.AudioTypes;
import tr.com.yavuzduran.stt.MeteredTranscriber;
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

	private final MeteredTranscriber transcriber;

	private final TenantJobs jobs;

	private final DescriptionBlocks blocks;

	private final TransactionTemplate tx;

	VoiceNoteService(InteractionRepository interactions, CustomerService customers, FileStorage storage,
			MeteredTranscriber transcriber, TenantJobs jobs, DescriptionBlocks blocks, TransactionTemplate tx) {
		this.interactions = interactions;
		this.customers = customers;
		this.storage = storage;
		this.transcriber = transcriber;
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
			text = transcriber.transcribe(file, note.getAudioContentType());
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
			// chat voice messages only fill their own entry; spoken notes also go to the description
			if (i.transcribed(text) && !text.isBlank() && i.getSource() == InteractionSource.VOICE) {
				customers.appendSystemBlock(i.getCustomerId(),
						blocks.block(InteractionSource.VOICE, i.getOccurredAt(), text));
			}
		}));
	}

	/**
	 * Imports chat messages (#13) into the customer's history: content-keyed, so a re-import adds nothing twice;
	 * voice messages are stored and transcribed like voice notes. One summary line goes to the description.
	 */
	public ExternalImportResult importChat(CurrentUser user, UUID customerId, InteractionSource source,
			List<ExternalMessage> messages, String summaryLabel) {
		return tx.execute(s -> {
			// locked: a second import of the same chat (or a merge) waits instead of failing on the unique key
			customers.lockVisible(user, customerId);
			var seen = new java.util.HashSet<>(interactions.findExternalKeys(customerId));
			int imported = 0;
			int already = 0;
			int voice = 0;
			Instant first = null;
			Instant last = null;
			for (ExternalMessage m : messages) {
				String key = key(m);
				if (!seen.add(key)) {
					already++;
					continue;
				}
				boolean isVoice = m.audio() != null && m.audio().length > 0;
				var entry = interactions.save(Interaction.imported(customerId, user.userId(), source,
						m.text() == null ? "" : m.text().strip(), m.occurredAt(), m.sender(), key, isVoice));
				if (isVoice) {
					String ext = m.audioFileName().substring(m.audioFileName().lastIndexOf('.') + 1).toLowerCase(java.util.Locale.ROOT);
					String type = switch (ext) {
						case "m4a", "mp4" -> "audio/mp4";
						case "aac" -> "audio/aac";
						case "mp3" -> "audio/mpeg";
						default -> "audio/ogg";
					};
					String path = storage.save("audio", entry.getId() + "." + (ext.equals("opus") ? "ogg" : ext),
							new java.io.ByteArrayInputStream(m.audio()));
					registerCleanupOnRollback(path);
					entry.attachAudio(path, type, m.audio().length);
					enqueueAfterCommit(entry.getId());
					voice++;
				}
				imported++;
				first = first == null || m.occurredAt().isBefore(first) ? m.occurredAt() : first;
				last = last == null || m.occurredAt().isAfter(last) ? m.occurredAt() : last;
			}
			if (imported > 0) {
				customers.touchContact(user, customerId, last);
			}
			// live messages (#25) arrive one by one and need no summary in the description
			if (imported > 0 && summaryLabel != null) {
				var day = java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy").withZone(blocks.zone());
				customers.appendSystemBlock(customerId, blocks.block(summaryLabel, Instant.now(),
						imported + " mesaj, " + day.format(first) + " – " + day.format(last)));
			}
			return new ExternalImportResult(imported, already, voice);
		});
	}

	/** Whether a message with this identity is already in the customer's history (checked before costly work). */
	@Transactional(readOnly = true)
	public boolean alreadyImported(UUID customerId, String identity) {
		return interactions.findExternalKeys(customerId)
			.contains(key(new ExternalMessage(Instant.EPOCH, null, null, null, null, identity)));
	}

	private static String key(ExternalMessage m) {
		try {
			var digest = java.security.MessageDigest.getInstance("SHA-256");
			String content = m.identity();
			return java.util.HexFormat.of().formatHex(digest.digest(content.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
		}
		catch (java.security.NoSuchAlgorithmException ex) {
			throw new IllegalStateException(ex);
		}
	}

	private Interaction visibleVoiceNote(CurrentUser user, UUID customerId, UUID id) {
		customers.get(user, customerId);
		return interactions.findById(id)
			.filter(i -> i.getCustomerId().equals(customerId)
					&& (i.getSource() == InteractionSource.VOICE || i.getTranscriptStatus() != null))
			.orElseThrow(() -> new NotFoundException("Kayıt bulunamadı"));
	}

	/** A deleted customer's history goes with it (FK cascade); its recordings must go too, after commit. */
	@org.springframework.context.event.EventListener
	void onCustomerDeleting(tr.com.yavuzduran.customer.CustomerDeleting event) {
		deleteFilesAfterCommit(interactions.findAudioPaths(event.customerId()));
	}

	/** Recordings of rows about to be deleted in this transaction. */
	void deleteFilesAfterCommit(List<String> paths) {
		if (paths.isEmpty()) {
			return;
		}
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCommit() {
				paths.forEach(storage::delete);
			}
		});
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
