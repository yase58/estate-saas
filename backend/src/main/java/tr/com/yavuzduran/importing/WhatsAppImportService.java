package tr.com.yavuzduran.importing;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.common.AppProperties;
import tr.com.yavuzduran.common.BadRequestException;
import tr.com.yavuzduran.common.PhoneNumbers;
import tr.com.yavuzduran.customer.CustomerFilter;
import tr.com.yavuzduran.customer.CustomerService;
import tr.com.yavuzduran.importing.dto.WhatsAppImportResponse;
import tr.com.yavuzduran.importing.dto.WhatsAppPreviewResponse;
import tr.com.yavuzduran.importing.dto.WhatsAppPreviewResponse.Candidate;
import tr.com.yavuzduran.importing.dto.WhatsAppPreviewResponse.Participant;
import tr.com.yavuzduran.interaction.ExternalMessage;
import tr.com.yavuzduran.interaction.InteractionSource;
import tr.com.yavuzduran.interaction.VoiceNoteService;

/**
 * WhatsApp chat import (#13, no AI): preview the export and suggest the customer, then add its messages to the
 * chosen customer's history as {@code WHATSAPP} entries. Voice messages in a {@code .zip} export are transcribed
 * locally.
 */
@Service
public class WhatsAppImportService {

	private final CustomerService customers;

	private final VoiceNoteService voiceNotes;

	private final PhoneNumbers phones;

	private final AppProperties properties;

	private final tr.com.yavuzduran.audit.AuditService audit;

	WhatsAppImportService(CustomerService customers, VoiceNoteService voiceNotes, PhoneNumbers phones,
			AppProperties properties, tr.com.yavuzduran.audit.AuditService audit) {
		this.audit = audit;
		this.customers = customers;
		this.voiceNotes = voiceNotes;
		this.phones = phones;
		this.properties = properties;
	}

	public WhatsAppPreviewResponse preview(CurrentUser user, String fileName, byte[] content) {
		var chat = WhatsAppChatParser.parse(fileName, content, properties.timezone(), false);
		if (chat.messages().isEmpty()) {
			throw new BadRequestException("Dosyada WhatsApp mesajı bulunamadı");
		}
		Map<String, Long> counts = chat.messages()
			.stream()
			.collect(Collectors.groupingBy(WhatsAppChatParser.Message::sender, LinkedHashMap::new, Collectors.counting()));
		var participants = counts.entrySet()
			.stream()
			.map(e -> new Participant(e.getKey(), e.getValue().intValue()))
			.toList();
		var candidates = new LinkedHashMap<UUID, Candidate>();
		// a sender saved without a name appears as its number
		for (String sender : counts.keySet()) {
			String phone = phone(sender);
			if (phone != null) {
				var check = customers.checkPhone(user, phone, null);
				if (check.customerId() != null) {
					candidates.putIfAbsent(check.customerId(),
							new Candidate(check.customerId(), check.customerName(), phone, "PHONE"));
				}
			}
		}
		var names = new ArrayList<String>();
		if (chat.title() != null) {
			names.add(chat.title());
		}
		names.addAll(counts.keySet());
		for (String name : names) {
			if (phone(name) != null || name.isBlank()) {
				continue;
			}
			var found = customers.search(user, new CustomerFilter(name, null, null, null, null, null, null), null, 0, 3);
			found.items().forEach(c -> candidates.putIfAbsent(c.id(), new Candidate(c.id(), c.fullName(), c.phone(), "NAME")));
		}
		var voice = (int) chat.messages()
			.stream()
			.filter(m -> m.attachment() != null && WhatsAppChatParser.isAudio(m.attachment()))
			.count();
		return new WhatsAppPreviewResponse(chat.title(), chat.messages().size(), voice,
				chat.messages().getFirst().occurredAt(), chat.messages().getLast().occurredAt(), participants,
				List.copyOf(candidates.values()));
	}

	public WhatsAppImportResponse importChat(CurrentUser user, UUID customerId, String fileName, byte[] content,
			boolean transcribeVoice) {
		var chat = WhatsAppChatParser.parse(fileName, content, properties.timezone(), transcribeVoice);
		if (chat.messages().isEmpty()) {
			throw new BadRequestException("Dosyada WhatsApp mesajı bulunamadı");
		}
		// Android exports have minute precision: two identical "Tamam"s in one minute are two messages. The n-th
		// occurrence in the file is part of the identity, so they stay apart and a re-import still matches.
		var occurrences = new java.util.HashMap<String, Integer>();
		var external = new ArrayList<ExternalMessage>();
		for (var m : chat.messages()) {
			String original = m.occurredAt().getEpochSecond() + "|" + m.sender() + "|"
					+ (m.text() == null ? "" : m.text().strip()) + "|" + (m.attachment() == null ? "" : m.attachment());
			String identity = original + "|" + occurrences.merge(original, 1, Integer::sum);
			external.add(toExternal(m, chat, transcribeVoice, identity));
		}
		var result = voiceNotes.importChat(user, customerId, InteractionSource.WHATSAPP, external,
				"WhatsApp içe aktarımı");
		if (result.imported() > 0) {
			audit.record(user, tr.com.yavuzduran.audit.AuditAction.CHAT_IMPORTED, "CUSTOMER", customerId,
					result.imported() + " WhatsApp mesajı");
		}
		return new WhatsAppImportResponse(result.imported(), result.alreadyThere(), result.voiceMessages());
	}

	private static ExternalMessage toExternal(WhatsAppChatParser.Message m, WhatsAppChatParser.Chat chat,
			boolean transcribeVoice, String identity) {
		if (m.attachment() == null) {
			return new ExternalMessage(m.occurredAt(), m.sender(), m.text(), null, null, identity);
		}
		byte[] audio = WhatsAppChatParser.isAudio(m.attachment()) ? chat.audio().get(m.attachment()) : null;
		if (audio != null && transcribeVoice) {
			return new ExternalMessage(m.occurredAt(), m.sender(), null, m.attachment(), audio, identity);
		}
		String label = WhatsAppChatParser.isAudio(m.attachment()) ? "[Sesli mesaj]" : "[Ek: " + m.attachment() + "]";
		return new ExternalMessage(m.occurredAt(), m.sender(), label, m.attachment(), null, identity);
	}

	private String phone(String sender) {
		if (!sender.matches("^[+0-9 ()\\-\\u00A0]{7,}$")) {
			return null;
		}
		try {
			return phones.normalize(sender);
		}
		catch (BadRequestException ex) {
			return null;
		}
	}

}
