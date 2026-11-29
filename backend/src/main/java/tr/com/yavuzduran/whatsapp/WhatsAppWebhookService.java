package tr.com.yavuzduran.whatsapp;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.common.BadRequestException;
import tr.com.yavuzduran.common.ConflictException;
import tr.com.yavuzduran.common.PhoneNumbers;
import tr.com.yavuzduran.common.SecretBox;
import tr.com.yavuzduran.customer.CustomerService;
import tr.com.yavuzduran.customer.Temperature;
import tr.com.yavuzduran.customer.dto.CustomerRequest;
import tr.com.yavuzduran.interaction.ExternalMessage;
import tr.com.yavuzduran.interaction.InteractionSource;
import tr.com.yavuzduran.interaction.VoiceNoteService;
import tr.com.yavuzduran.tenant.TenantContext;
import tr.com.yavuzduran.tenant.TenantJobs;
import tr.com.yavuzduran.user.Role;
import tr.com.yavuzduran.user.UserService;

/**
 * Webhooks from Meta for a connected number (#25). The connection named in the URL decides the office; nothing in
 * the payload is trusted before its signature checks out with that connection's app secret. Each message goes into
 * the history of the customer with the sender's number, or of a new customer owned by the connection's user.
 */
@Service
public class WhatsAppWebhookService {

	private static final Logger log = LoggerFactory.getLogger(WhatsAppWebhookService.class);

	/** Meta batches at most a few messages; a payload with more is not handled beyond this many. */
	static final int MAX_MESSAGES_PER_PAYLOAD = 50;

	/** WhatsApp's own limit for audio files. */
	static final long MAX_AUDIO_BYTES = 16L * 1024 * 1024;

	public enum Outcome {
		OK, UNKNOWN, BAD_SIGNATURE
	}

	private final WhatsAppConnectionRepository connections;

	private final CustomerService customers;

	private final VoiceNoteService voiceNotes;

	private final UserService users;

	private final PhoneNumbers phones;

	private final SecretBox secrets;

	private final JsonMapper json;

	private final JdbcTemplate jdbc;

	private final TransactionTemplate tx;

	private final TenantJobs jobs;

	private final Clock clock;

	WhatsAppWebhookService(WhatsAppConnectionRepository connections, CustomerService customers,
			VoiceNoteService voiceNotes, UserService users, PhoneNumbers phones, SecretBox secrets, JsonMapper json,
			JdbcTemplate jdbc, TransactionTemplate tx, TenantJobs jobs, Clock businessClock) {
		this.connections = connections;
		this.customers = customers;
		this.voiceNotes = voiceNotes;
		this.users = users;
		this.phones = phones;
		this.secrets = secrets;
		this.json = json;
		this.jdbc = jdbc;
		this.tx = tx;
		this.jobs = jobs;
		this.clock = businessClock;
	}

	/** Meta's subscription check: echo the challenge when the verify token matches. */
	public Optional<String> verify(UUID connectionId, String mode, String verifyToken, String challenge) {
		if (!"subscribe".equals(mode) || verifyToken == null || challenge == null) {
			return Optional.empty();
		}
		UUID tenant = tenantOf(connectionId);
		if (tenant == null) {
			return Optional.empty();
		}
		return TenantContext.call(tenant, () -> tx.execute(s -> connections.findById(connectionId)
			.filter(c -> MessageDigest.isEqual(c.getVerifyToken().getBytes(StandardCharsets.UTF_8),
					verifyToken.getBytes(StandardCharsets.UTF_8)))
			.map(c -> challenge)));
	}

	public Outcome receive(UUID connectionId, byte[] body, String signature) {
		UUID tenant = tenantOf(connectionId);
		if (tenant == null) {
			return Outcome.UNKNOWN;
		}
		return TenantContext.call(tenant, () -> {
			var connection = tx.execute(s -> connections.findById(connectionId).orElse(null));
			if (connection == null) {
				return Outcome.UNKNOWN;
			}
			if (!signatureMatches(secrets.decrypt(connection.getAppSecretSealed()), body, signature)) {
				log.warn("WhatsApp webhook with a bad signature for connection {}", connectionId);
				return Outcome.BAD_SIGNATURE;
			}
			String problem = null;
			try {
				handle(tenant, connection, json.readTree(body));
			}
			catch (tools.jackson.core.JacksonException ex) {
				problem = "Okunamayan webhook içeriği";
			}
			catch (RuntimeException ex) {
				// Meta retries failed deliveries; a persistent problem is shown on the settings screen
				log.error("WhatsApp webhook for connection {} failed", connectionId, ex);
				problem = "Bir mesaj işlenemedi; Meta tekrar gönderecek. Sorun sürerse yöneticinize bildirin.";
				recordEvent(connectionId, problem);
				throw ex;
			}
			recordEvent(connectionId, problem);
			return Outcome.OK;
		});
	}

	private void handle(UUID tenant, WhatsAppConnection connection, JsonNode payload) {
		if (!"whatsapp_business_account".equals(HttpWhatsAppGraph.text(payload, "object"))) {
			return;
		}
		var writer = writer(tenant, connection);
		String ownerName = users.get(connection.getUserId()).getFullName();
		int handled = 0;
		for (JsonNode entry : list(payload.get("entry"))) {
			for (JsonNode change : list(entry.get("changes"))) {
				String field = HttpWhatsAppGraph.text(change, "field");
				JsonNode value = change.get("value");
				if (value == null || !connection.getPhoneNumberId()
					.equals(HttpWhatsAppGraph.text(value.path("metadata"), "phone_number_id"))) {
					// another number of the same Meta app; not this connection's
					continue;
				}
				if ("messages".equals(field)) {
					Map<String, String> names = new HashMap<>();
					for (JsonNode contact : list(value.get("contacts"))) {
						String waId = HttpWhatsAppGraph.text(contact, "wa_id");
						String name = HttpWhatsAppGraph.text(contact.path("profile"), "name");
						if (waId != null && name != null) {
							names.put(waId, name);
						}
					}
					for (JsonNode message : list(value.get("messages"))) {
						if (++handled > MAX_MESSAGES_PER_PAYLOAD) {
							return;
						}
						String from = HttpWhatsAppGraph.text(message, "from");
						message(tenant, connection, writer, from, names.get(from), message, false, ownerName);
					}
				}
				else if ("smb_message_echoes".equals(field)) {
					// sent by the user from the WhatsApp Business app on the same number
					for (JsonNode message : list(value.get("message_echoes"))) {
						if (++handled > MAX_MESSAGES_PER_PAYLOAD) {
							return;
						}
						message(tenant, connection, writer, HttpWhatsAppGraph.text(message, "to"), null, message, true,
								ownerName);
					}
				}
			}
		}
	}

	private void message(UUID tenant, WhatsAppConnection connection, CurrentUser writer, String counterpart,
			String profileName, JsonNode message, boolean outgoing, String ownerName) {
		String id = HttpWhatsAppGraph.text(message, "id");
		String type = HttpWhatsAppGraph.text(message, "type");
		String timestamp = HttpWhatsAppGraph.text(message, "timestamp");
		if (id == null || type == null || counterpart == null || !counterpart.matches("^[0-9]{6,20}$")) {
			return;
		}
		String phone;
		try {
			phone = phones.normalize("+" + counterpart);
		}
		catch (BadRequestException ex) {
			return;
		}
		if (phone == null || "reaction".equals(type) || "system".equals(type) || "ephemeral".equals(type)) {
			return;
		}
		Instant at = occurredAt(timestamp);
		String sender = outgoing ? ownerName : (profileName != null ? profileName : phone);
		String identity = "wa:" + id;
		UUID customerId = customerFor(writer, connection, phone, profileName);
		if ("audio".equals(type)) {
			String mediaId = HttpWhatsAppGraph.text(message.path("audio"), "id");
			if (mediaId != null) {
				// retried deliveries must not download the same file again
				if (voiceNotes.alreadyImported(customerId, identity)) {
					return;
				}
				jobs.enqueueIn(tenant, t -> new FetchWhatsAppAudio(t, connection.getId(), customerId, mediaId, identity,
						at.getEpochSecond(), sender));
				return;
			}
		}
		String text = describe(type, message);
		voiceNotes.importChat(writer, customerId, InteractionSource.WHATSAPP,
				List.of(new ExternalMessage(at, sender, text, null, null, identity)), null);
	}

	/** Called by {@link FetchWhatsAppAudioHandler}, in the office's context. */
	void importAudio(FetchWhatsAppAudio job, WhatsAppGraph graph) {
		// the user or office may have been closed since the message arrived
		if (!job.tenantId().equals(tenantOf(job.connectionId()))) {
			return;
		}
		var connection = tx.execute(s -> connections.findById(job.connectionId()).orElse(null));
		if (connection == null) {
			return;
		}
		var writer = writer(job.tenantId(), connection);
		Instant at = Instant.ofEpochSecond(job.occurredAtEpochSecond());
		ExternalMessage message;
		try {
			var media = graph.media(job.mediaId(), secrets.decrypt(connection.getAccessTokenSealed()), MAX_AUDIO_BYTES);
			message = new ExternalMessage(at, job.sender(), null, "whatsapp." + extension(media.mimeType()),
					media.bytes(), job.identity());
		}
		catch (WhatsAppGraph.WhatsAppGraphException ex) {
			log.warn("WhatsApp voice message {} could not be downloaded: {}", job.identity(), ex.getMessage());
			message = new ExternalMessage(at, job.sender(), "[Sesli mesaj indirilemedi]", null, null, job.identity());
		}
		voiceNotes.importChat(writer, job.customerId(), InteractionSource.WHATSAPP, List.of(message), null);
	}

	/**
	 * Writes as the connection's user with their real role. The signature only proves the payload was signed with
	 * the app secret the user typed in, so a webhook may do no more than the user could do in the app: an agent's
	 * number never writes into a colleague's customer.
	 */
	private CurrentUser writer(UUID tenant, WhatsAppConnection connection) {
		Role role = users.get(connection.getUserId()).getRole();
		return new CurrentUser(connection.getUserId(), tenant, role);
	}

	private UUID customerFor(CurrentUser writer, WhatsAppConnection connection, String phone, String profileName) {
		for (int attempt = 0; attempt < 2; attempt++) {
			var check = customers.checkPhone(writer, phone, null);
			if (check.customerId() != null) {
				return check.customerId();
			}
			// another agent's customer: the conversation is this user's, kept in their own record; the office admin
			// can merge the two (duplicates view)
			boolean someoneElses = check.exists();
			String name = profileName == null || profileName.isBlank() ? phone : profileName.strip();
			name = name.length() > 160 ? name.substring(0, 160) : name;
			try {
				return customers.create(writer, new CustomerRequest(name, phone, null, Temperature.WARM, 50, null, null,
						null, null, List.of(), connection.getUserId(), "WhatsApp"), someoneElses).id();
			}
			catch (ConflictException ex) {
				// created by a concurrent delivery for the same number; look it up again
			}
		}
		throw new IllegalStateException("No customer for " + phone);
	}

	static String describe(String type, JsonNode m) {
		return switch (type) {
			case "text" -> HttpWhatsAppGraph.text(m.path("text"), "body");
			case "image" -> label("[Fotoğraf]", HttpWhatsAppGraph.text(m.path("image"), "caption"));
			case "video" -> label("[Video]", HttpWhatsAppGraph.text(m.path("video"), "caption"));
			case "document" -> label("[Belge: " + Optional.ofNullable(HttpWhatsAppGraph.text(m.path("document"), "filename"))
				.orElse("dosya") + "]", HttpWhatsAppGraph.text(m.path("document"), "caption"));
			case "sticker" -> "[Çıkartma]";
			case "location" -> {
				JsonNode l = m.path("location");
				var parts = new ArrayList<String>();
				for (String f : new String[] { "name", "address" }) {
					String v = HttpWhatsAppGraph.text(l, f);
					if (v != null) {
						parts.add(v);
					}
				}
				String lat = HttpWhatsAppGraph.text(l, "latitude");
				String lng = HttpWhatsAppGraph.text(l, "longitude");
				if (lat != null && lng != null) {
					parts.add("https://maps.google.com/?q=" + lat + "," + lng);
				}
				yield "[Konum] " + String.join(", ", parts);
			}
			case "contacts" -> {
				var names = new ArrayList<String>();
				for (JsonNode c : list(m.get("contacts"))) {
					String n = HttpWhatsAppGraph.text(c.path("name"), "formatted_name");
					var numbers = new ArrayList<String>();
					for (JsonNode p : list(c.get("phones"))) {
						String v = HttpWhatsAppGraph.text(p, "phone");
						if (v != null) {
							numbers.add(v);
						}
					}
					names.add((n == null ? "" : n) + (numbers.isEmpty() ? "" : " " + String.join(", ", numbers)));
				}
				yield "[Kişi kartı] " + String.join("; ", names).strip();
			}
			case "button" -> HttpWhatsAppGraph.text(m.path("button"), "text");
			case "interactive" -> Optional.ofNullable(HttpWhatsAppGraph.text(m.path("interactive").path("button_reply"), "title"))
				.orElse(HttpWhatsAppGraph.text(m.path("interactive").path("list_reply"), "title"));
			case "audio" -> "[Sesli mesaj]";
			default -> "[Desteklenmeyen mesaj türü: " + type + "]";
		};
	}

	/**
	 * The message time, if plausible: Meta delivers within days (retries last up to a week). Anything else is taken
	 * as now, so a payload cannot push a customer's last contact into the future or far past.
	 */
	private Instant occurredAt(String timestamp) {
		Instant now = clock.instant();
		if (timestamp == null || !timestamp.matches("^[0-9]{1,12}$")) {
			return now;
		}
		Instant at = Instant.ofEpochSecond(Long.parseLong(timestamp));
		return at.isAfter(now.plusSeconds(300)) || at.isBefore(now.minus(java.time.Duration.ofDays(8))) ? now : at;
	}

	private static String label(String label, String caption) {
		return caption == null || caption.isBlank() ? label : label + " " + caption;
	}

	private static String extension(String mimeType) {
		String type = mimeType == null ? "" : mimeType.toLowerCase(Locale.ROOT);
		if (type.startsWith("audio/mp4") || type.startsWith("audio/m4a")) {
			return "m4a";
		}
		if (type.startsWith("audio/mpeg")) {
			return "mp3";
		}
		if (type.startsWith("audio/aac")) {
			return "aac";
		}
		return "opus";
	}

	static boolean signatureMatches(String appSecret, byte[] body, String header) {
		if (header == null || !header.startsWith("sha256=")) {
			return false;
		}
		try {
			var mac = Mac.getInstance("HmacSHA256");
			mac.init(new SecretKeySpec(appSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
			byte[] expected = mac.doFinal(body);
			byte[] given;
			try {
				given = HexFormat.of().parseHex(header.substring("sha256=".length()).strip().toLowerCase(Locale.ROOT));
			}
			catch (IllegalArgumentException ex) {
				return false;
			}
			return MessageDigest.isEqual(expected, given);
		}
		catch (GeneralSecurityException ex) {
			throw new IllegalStateException(ex);
		}
	}

	private void recordEvent(UUID connectionId, String problem) {
		tx.executeWithoutResult(s -> connections.findById(connectionId).ifPresent(c -> {
			c.received(clock.instant());
			c.failed(problem);
		}));
	}

	private UUID tenantOf(UUID connectionId) {
		return jdbc.queryForObject("select whatsapp_connection_tenant(?)", UUID.class, connectionId);
	}

	private static List<JsonNode> list(JsonNode array) {
		var out = new ArrayList<JsonNode>();
		if (array != null && array.isArray()) {
			for (int i = 0; i < array.size(); i++) {
				out.add(array.get(i));
			}
		}
		return out;
	}

}
