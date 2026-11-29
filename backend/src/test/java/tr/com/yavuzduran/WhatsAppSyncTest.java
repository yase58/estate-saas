package tr.com.yavuzduran;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static tr.com.yavuzduran.support.Fixtures.xsrf;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import tr.com.yavuzduran.support.FakeSpeechToText;
import tr.com.yavuzduran.support.FakeWhatsAppGraph;
import tr.com.yavuzduran.support.Fixtures;
import tr.com.yavuzduran.support.Fixtures.TestUser;
import tr.com.yavuzduran.support.IntegrationTest;
import tr.com.yavuzduran.user.Role;

/** Live WhatsApp sync through the Cloud API webhook (#25). */
@IntegrationTest
class WhatsAppSyncTest {

	private static final AtomicLong NUMBERS = new AtomicLong(System.nanoTime() % 1_000_000_000L);

	@Autowired
	MockMvc mvc;

	@Autowired
	Fixtures fixtures;

	UUID office;

	TestUser admin;

	TestUser agent;

	TestUser otherAgent;

	TestUser outsider;

	@BeforeEach
	void setUp() {
		FakeSpeechToText.failing = false;
		office = fixtures.office("WA Ofis");
		admin = fixtures.user(office, Role.TENANT_ADMIN);
		agent = fixtures.user(office, Role.AGENT);
		otherAgent = fixtures.user(office, Role.AGENT);
		outsider = fixtures.user(fixtures.office("WA Başka"), Role.TENANT_ADMIN);
	}

	@Test
	void connectingChecksTheCredentialsAndANumberConnectsOnce() throws Exception {
		String number = newNumberId();
		mvc.perform(connect(agent, number, "wrong-token", "s")).andExpect(status().isBadRequest());
		mvc.perform(connect(agent, "12ab", FakeWhatsAppGraph.GOOD_TOKEN, "s")).andExpect(status().isBadRequest());
		mvc.perform(get("/whatsapp/connection").cookie(agent.accessCookie())).andExpect(jsonPath("$.connected").value(false));

		var first = connection(agent, number, "secret-1");
		mvc.perform(get("/whatsapp/connection").cookie(agent.accessCookie()))
			.andExpect(jsonPath("$.connected").value(true))
			.andExpect(jsonPath("$.phoneNumberId").value(number))
			.andExpect(jsonPath("$.webhookPath").value(first.path()));
		// tokens never come back
		String json = mvc.perform(get("/whatsapp/connection").cookie(agent.accessCookie())).andReturn().getResponse().getContentAsString();
		assertThat(json).doesNotContain(FakeWhatsAppGraph.GOOD_TOKEN).doesNotContain("secret-1");
		// renewing keeps the URL and verify token
		var renewed = connection(agent, number, "secret-2");
		assertThat(renewed).isEqualTo(first);

		// the same number cannot be connected by anyone else, in this office or another
		mvc.perform(connect(otherAgent, number, FakeWhatsAppGraph.GOOD_TOKEN, "x")).andExpect(status().isConflict());
		mvc.perform(connect(outsider, number, FakeWhatsAppGraph.GOOD_TOKEN, "x")).andExpect(status().isConflict());
		mvc.perform(get("/whatsapp/connection").cookie(otherAgent.accessCookie())).andExpect(jsonPath("$.connected").value(false));

		mvc.perform(delete("/whatsapp/connection").with(xsrf()).cookie(agent.accessCookie())).andExpect(status().isNoContent());
		mvc.perform(post(first.webhook()).content("{}")).andExpect(status().isNotFound());
	}

	@Test
	void metaVerifiesTheSubscriptionWithTheVerifyToken() throws Exception {
		var c = connection(agent, newNumberId(), "secret");
		mvc.perform(get(c.webhook()).param("hub.mode", "subscribe")
			.param("hub.verify_token", c.verifyToken())
			.param("hub.challenge", "1158201444")).andExpect(status().isOk()).andExpect(content().string("1158201444"));
		mvc.perform(get(c.webhook()).param("hub.mode", "subscribe")
			.param("hub.verify_token", "wrong")
			.param("hub.challenge", "1")).andExpect(status().isForbidden());
		mvc.perform(get("/whatsapp/webhook/" + UUID.randomUUID()).param("hub.mode", "subscribe")
			.param("hub.verify_token", c.verifyToken())
			.param("hub.challenge", "1")).andExpect(status().isForbidden());
	}

	@Test
	void signedMessagesLandInTheRightHistoryOnce() throws Exception {
		String number = newNumberId();
		var c = connection(agent, number, "app-secret");
		String known = createCustomer(agent, "Bilinen Müşteri", "+90 532 111 22 33");
		// a colleague's customer with another number
		String colleagues = createCustomer(otherAgent, "Meslektaşın Müşterisi", "+90 532 444 55 66");

		String payload = messages(number, "905321112233", "Ali Profil", "wamid.A1", "text", "{\"body\":\"Daire hâlâ satılık mı?\"}");
		// unsigned or wrongly signed: rejected, nothing written
		mvc.perform(post(c.webhook()).content(payload)).andExpect(status().isUnauthorized());
		mvc.perform(post(c.webhook()).header("X-Hub-Signature-256", sign("other-secret", payload)).content(payload))
			.andExpect(status().isUnauthorized());
		assertThat(history(agent, known)).isEmpty();

		deliver(c, "app-secret", payload);
		deliver(c, "app-secret", payload);
		assertThat(history(agent, known)).containsExactly("Daire hâlâ satılık mı?");
		mvc.perform(get("/customers/" + known + "/interactions").cookie(agent.accessCookie()))
			.andExpect(jsonPath("$[0].source").value("WHATSAPP"))
			.andExpect(jsonPath("$[0].externalSender").value("Ali Profil"));

		// the agent signs payloads with their own app secret, so a webhook may do no more than the agent can: a
		// colleague's customer is never written; the conversation goes into a record of the agent's own
		deliver(c, "app-secret", messages(number, "905324445566", "Sahte", "wamid.F1", "text", "{\"body\":\"uydurma\"}"));
		assertThat(history(otherAgent, colleagues)).isEmpty();
		assertThat(customersWithPhone(agent, "+905324445566")).hasSize(1).doesNotContain(colleagues);

		// a timestamp far in the future is taken as now
		long future = Instant.now().plus(Duration.ofDays(3650)).getEpochSecond();
		deliver(c, "app-secret", messages(number, "905321112233", "Ali Profil", "wamid.T1", "text", "{\"body\":\"gelecek\"}")
			.replaceFirst("\"timestamp\":\"[0-9]+\"", "\"timestamp\":\"" + future + "\""));
		String times = mvc.perform(get("/customers/" + known + "/interactions").cookie(agent.accessCookie()))
			.andReturn().getResponse().getContentAsString();
		List<String> at = JsonPath.read(times, "$[?(@.body == 'gelecek')].occurredAt");
		assertThat(Instant.parse(at.getFirst())).isBefore(Instant.now().plusSeconds(60));

		// oversized bodies are refused before anything is read
		mvc.perform(post(c.webhook()).content(new byte[1024 * 1024 + 1])).andExpect(status().isPayloadTooLarge());

		// an unknown number becomes a new customer of the connected agent
		deliver(c, "app-secret", messages(number, "905339998877", "Yeni Kişi", "wamid.B1", "image", "{\"id\":\"m1\",\"caption\":\"Salon\"}"));
		String list = mvc.perform(get("/customers").param("q", "Yeni Kişi").cookie(agent.accessCookie()))
			.andReturn()
			.getResponse()
			.getContentAsString();
		List<String> ids = JsonPath.read(list, "$.items[?(@.phone == '+905339998877')].id");
		assertThat(ids).hasSize(1);
		assertThat(history(agent, ids.getFirst())).containsExactly("[Fotoğraf] Salon");

		// what the agent sends from the WhatsApp Business app on the same number comes in as an echo
		deliver(c, "app-secret", echo(number, "905339998877", "wamid.C1", "Yarın 14:00 uygun mu?"));
		assertThat(history(agent, ids.getFirst())).contains("Yarın 14:00 uygun mu?");
		String echoes = mvc.perform(get("/customers/" + ids.getFirst() + "/interactions").cookie(agent.accessCookie()))
			.andReturn()
			.getResponse()
			.getContentAsString();
		List<String> senders = JsonPath.read(echoes, "$[?(@.body == 'Yarın 14:00 uygun mu?')].externalSender");
		assertThat(senders).hasSize(1).doesNotContain("905339998877");
	}

	@Test
	void voiceMessagesAreDownloadedAndTranscribed() throws Exception {
		String number = newNumberId();
		var c = connection(agent, number, "app-secret");
		deliver(c, "app-secret", messages(number, "905301234567", "Sesli Kişi", "wamid.V1", "audio", "{\"id\":\"media-77\",\"voice\":true}"));
		String customer = awaitCustomer("+905301234567");
		Instant deadline = Instant.now().plus(Duration.ofSeconds(45));
		while (Instant.now().isBefore(deadline) && !history(agent, customer).contains("Sesli mesajın metni media-77")) {
			Thread.sleep(250);
		}
		assertThat(history(agent, customer)).contains("Sesli mesajın metni media-77");
	}

	@Test
	void aWebhookOnlyWritesIntoItsOwnConnectionsOffice() throws Exception {
		String mine = newNumberId();
		String theirs = newNumberId();
		var c = connection(agent, mine, "my-secret");
		var other = connection(outsider, theirs, "their-secret");
		// the other office's payload, signed with its secret, sent to this office's URL: rejected
		String payload = messages(theirs, "905350000001", "Yabancı", "wamid.X1", "text", "{\"body\":\"merhaba\"}");
		mvc.perform(post(c.webhook()).header("X-Hub-Signature-256", sign("their-secret", payload)).content(payload))
			.andExpect(status().isUnauthorized());
		// signed correctly but about another number: ignored
		deliver(c, "my-secret", payload);
		assertThat(customersWithPhone(agent, "+905350000001")).isEmpty();
		assertThat(customersWithPhone(admin, "+905350000001")).isEmpty();
		deliver(other, "their-secret", payload);
		assertThat(customersWithPhone(outsider, "+905350000001")).hasSize(1);
		assertThat(customersWithPhone(admin, "+905350000001")).isEmpty();

		// a deactivated user's number stops syncing
		mvc.perform(put("/users/" + agent.id()).with(xsrf())
			.cookie(admin.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"fullName\":\"Pasif\",\"role\":\"AGENT\",\"active\":false}")).andExpect(status().isOk());
		String late = messages(mine, "905350000002", "Geç", "wamid.X2", "text", "{\"body\":\"geç\"}");
		mvc.perform(post(c.webhook()).header("X-Hub-Signature-256", sign("my-secret", late)).content(late))
			.andExpect(status().isNotFound());
	}

	// --- helpers

	record Connection(String path, String verifyToken) {
		String webhook() {
			return path.substring("/api".length());
		}
	}

	private Connection connection(TestUser user, String number, String secret) throws Exception {
		String json = mvc.perform(connect(user, number, FakeWhatsAppGraph.GOOD_TOKEN, secret))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
		return new Connection(JsonPath.read(json, "$.webhookPath"), JsonPath.read(json, "$.verifyToken"));
	}

	private org.springframework.test.web.servlet.RequestBuilder connect(TestUser user, String number, String token,
			String secret) {
		return put("/whatsapp/connection").with(xsrf())
			.cookie(user.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"phoneNumberId\":\"" + number + "\",\"accessToken\":\"" + token + "\",\"appSecret\":\"" + secret + "\"}");
	}

	private void deliver(Connection c, String secret, String payload) throws Exception {
		mvc.perform(post(c.webhook()).header("X-Hub-Signature-256", sign(secret, payload))
			.contentType(MediaType.APPLICATION_JSON)
			.content(payload)).andExpect(status().isOk());
	}

	private static String sign(String secret, String payload) throws Exception {
		var mac = Mac.getInstance("HmacSHA256");
		mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
		return "sha256=" + HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
	}

	private static String messages(String number, String from, String name, String id, String type, String content) {
		long ts = Instant.now().getEpochSecond();
		return """
				{"object":"whatsapp_business_account","entry":[{"id":"WABA","changes":[{"field":"messages","value":{
				"messaging_product":"whatsapp","metadata":{"display_phone_number":"905550000000","phone_number_id":"%s"},
				"contacts":[{"profile":{"name":"%s"},"wa_id":"%s"}],
				"messages":[{"from":"%s","id":"%s","timestamp":"%d","type":"%s","%s":%s}]}}]}]}
				""".formatted(number, name, from, from, id, ts, type, type, content);
	}

	private static String echo(String number, String to, String id, String text) {
		long ts = Instant.now().getEpochSecond();
		return """
				{"object":"whatsapp_business_account","entry":[{"id":"WABA","changes":[{"field":"smb_message_echoes","value":{
				"messaging_product":"whatsapp","metadata":{"display_phone_number":"905550000000","phone_number_id":"%s"},
				"message_echoes":[{"from":"905550000000","to":"%s","id":"%s","timestamp":"%d","type":"text","text":{"body":"%s"}}]}}]}]}
				""".formatted(number, to, id, ts, text);
	}

	private String createCustomer(TestUser user, String name, String phone) throws Exception {
		return JsonPath.read(mvc.perform(post("/customers").with(xsrf())
			.cookie(user.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"fullName\":\"" + name + "\",\"phone\":\"" + phone + "\",\"temperature\":\"WARM\",\"score\":10}"))
			.andExpect(status().isCreated())
			.andReturn()
			.getResponse()
			.getContentAsString(), "$.id");
	}

	private List<String> history(TestUser user, String customer) throws Exception {
		String json = mvc.perform(get("/customers/" + customer + "/interactions").cookie(user.accessCookie()))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
		return JsonPath.read(json, "$[*].body");
	}

	private List<String> customersWithPhone(TestUser user, String phone) throws Exception {
		String json = mvc.perform(get("/customers").param("size", "100").cookie(user.accessCookie()))
			.andReturn()
			.getResponse()
			.getContentAsString();
		return JsonPath.read(json, "$.items[?(@.phone == '" + phone + "')].id");
	}

	private String awaitCustomer(String phone) throws Exception {
		List<String> ids = customersWithPhone(agent, phone);
		assertThat(ids).hasSize(1);
		return ids.getFirst();
	}

	private static String newNumberId() {
		return String.valueOf(100_000_000_000L + NUMBERS.incrementAndGet());
	}

}
