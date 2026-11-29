package tr.com.yavuzduran.interaction;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tr.com.yavuzduran.common.BadRequestException;
import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.common.NotFoundException;
import tr.com.yavuzduran.customer.CustomerService;
import tr.com.yavuzduran.interaction.dto.InteractionResponse;
import tr.com.yavuzduran.user.User;
import tr.com.yavuzduran.user.UserService;

/** A customer's history. Access follows the customer: whoever may see the customer sees its history. */
@Service
public class InteractionService {

	private static final Set<InteractionSource> MANUAL = EnumSet.of(InteractionSource.TEXT, InteractionSource.CALL,
			InteractionSource.MEETING);

	/** Imported messages are records of what the customer wrote and are never edited (CLAUDE.md rule 5). */
	private static final Set<InteractionSource> IMMUTABLE = EnumSet.of(InteractionSource.WHATSAPP,
			InteractionSource.IMPORT);

	private final InteractionRepository interactions;

	private final CustomerService customers;

	private final UserService users;

	private final DescriptionBlocks blocks;

	private final VoiceNoteService voiceNotes;

	InteractionService(InteractionRepository interactions, CustomerService customers, UserService users,
			DescriptionBlocks blocks, @org.springframework.context.annotation.Lazy VoiceNoteService voiceNotes) {
		this.voiceNotes = voiceNotes;
		this.interactions = interactions;
		this.customers = customers;
		this.users = users;
		this.blocks = blocks;
	}

	@Transactional(readOnly = true)
	public List<InteractionResponse> list(CurrentUser user, UUID customerId) {
		customers.get(user, customerId);
		var names = authorNames();
		return interactions.findByCustomerIdOrderByOccurredAtDescIdDesc(customerId)
			.stream()
			.map(i -> InteractionResponse.of(i, names.get(i.getAuthorUserId())))
			.toList();
	}

	@Transactional
	public InteractionResponse add(CurrentUser user, UUID customerId, InteractionSource source, String body,
			Instant occurredAt) {
		if (!MANUAL.contains(source)) {
			throw new BadRequestException("Bu kayıt türü elle eklenemez");
		}
		return record(user, customerId, source, body, occurredAt);
	}

	/** Adds an entry of any source (voice transcripts, imports); for other features, not for the REST API. */
	@Transactional
	public InteractionResponse record(CurrentUser user, UUID customerId, InteractionSource source, String body,
			Instant occurredAt) {
		customers.get(user, customerId);
		Instant at = occurredAt == null ? Instant.now() : occurredAt;
		var saved = interactions.save(new Interaction(customerId, user.userId(), source, body.strip(), at));
		customers.touchContact(user, customerId, at);
		if (DescriptionBlocks.appendsToDescription(source)) {
			customers.appendSystemBlock(customerId, blocks.block(source, at, saved.getBody()));
		}
		return InteractionResponse.of(saved, authorNames().get(user.userId()));
	}

	/** The author or an office admin may correct an entry's text. */
	@Transactional
	public InteractionResponse correct(CurrentUser user, UUID customerId, UUID id, String body) {
		customers.get(user, customerId);
		var interaction = interactions.findById(id)
			.filter(i -> i.getCustomerId().equals(customerId))
			.orElseThrow(() -> new NotFoundException("Kayıt bulunamadı"));
		if (!user.isOfficeAdmin() && !interaction.getAuthorUserId().equals(user.userId())) {
			throw new NotFoundException("Kayıt bulunamadı");
		}
		// an imported voice message speech-to-text could not read may be typed in by hand; message text never changes
		boolean unreadVoice = interaction.getTranscriptStatus() == TranscriptStatus.FAILED
				&& interaction.getBody().isBlank();
		if (IMMUTABLE.contains(interaction.getSource()) && !unreadVoice) {
			throw new BadRequestException("İçe aktarılan mesajlar düzeltilemez");
		}
		if (interaction.getTranscriptStatus() == TranscriptStatus.PENDING) {
			throw new BadRequestException("Kayıt henüz yazıya çevriliyor");
		}
		String before = interaction.getBody();
		boolean failedVoice = interaction.getTranscriptStatus() == TranscriptStatus.FAILED;
		interaction.correct(body.strip());
		if (failedVoice) {
			// the agent wrote what the machine could not: the note is done, nothing will be transcribed over it
			interaction.writtenByHand();
		}
		if (DescriptionBlocks.appendsToDescription(interaction.getSource()) && !interaction.getBody().equals(before)) {
			Instant now = Instant.now();
			customers.appendSystemBlock(customerId, before.isBlank()
					? blocks.block(interaction.getSource(), interaction.getOccurredAt(), interaction.getBody())
					: blocks.correctionBlock(interaction.getSource(), now, interaction.getBody()));
		}
		return InteractionResponse.of(interaction, authorNames().get(interaction.getAuthorUserId()));
	}

	InteractionResponse response(Interaction interaction) {
		return InteractionResponse.of(interaction, authorNames().get(interaction.getAuthorUserId()));
	}

	private Map<UUID, String> authorNames() {
		return users.list().stream().collect(Collectors.toMap(User::getId, User::getFullName, (a, b) -> a));
	}

	/** History of a merged duplicate moves to the kept customer (#12). */
	@org.springframework.context.event.EventListener
	void onCustomerMerging(tr.com.yavuzduran.customer.CustomerMerging event) {
		voiceNotes.deleteFilesAfterCommit(
				interactions.findAudioPathsOfImportedAlsoIn(event.fromCustomerId(), event.intoCustomerId()));
		interactions.deleteImportedAlsoIn(event.fromCustomerId(), event.intoCustomerId());
		interactions.moveToCustomer(event.fromCustomerId(), event.intoCustomerId());
	}

}
