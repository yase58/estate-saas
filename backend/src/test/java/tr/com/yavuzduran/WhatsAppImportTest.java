package tr.com.yavuzduran;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static tr.com.yavuzduran.support.Fixtures.xsrf;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import tr.com.yavuzduran.support.FakeSpeechToText;
import tr.com.yavuzduran.support.Fixtures;
import tr.com.yavuzduran.support.Fixtures.TestUser;
import tr.com.yavuzduran.support.IntegrationTest;
import tr.com.yavuzduran.user.Role;

/** WhatsApp chat import into the customer's history (#13). */
@IntegrationTest
class WhatsAppImportTest {

	static final String CHAT = """
			12.03.2026 09:15 - Mesajlar ve aramalar uçtan uca şifrelidir.
			12.03.2026 09:16 - Ali Veli: Merhaba, Çukurambar'daki daire duruyor mu?
			12.03.2026 09:20 - Danışman: Evet, hafta sonu gösterebilirim.
			13.03.2026 18:02 - Ali Veli: PTT-20260313-WA0001.opus (dosya ekli)
			""";

	@Autowired
	MockMvc mvc;

	@Autowired
	Fixtures fixtures;

	TestUser agent;

	TestUser otherAgent;

	TestUser outsider;

	String customer;

	@BeforeEach
	void setUp() throws Exception {
		FakeSpeechToText.failing = false;
		UUID office = fixtures.office("Sohbet");
		agent = fixtures.user(office, Role.AGENT);
		otherAgent = fixtures.user(office, Role.AGENT);
		outsider = fixtures.user(fixtures.office("Dışarı"), Role.TENANT_ADMIN);
		customer = JsonPath.read(mvc.perform(post("/customers").with(xsrf())
			.cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"fullName\":\"Ali Veli\",\"phone\":\"05321234567\",\"temperature\":\"WARM\",\"score\":50,"
					+ "\"description\":\"Elle yazılan.\"}"))
			.andReturn().getResponse().getContentAsString(), "$.id");
	}

	@Test
	void previewSuggestsTheCustomerByNameOrNumberOnlyToThoseWhoSeeIt() throws Exception {
		mvc.perform(multipart("/imports/whatsapp/preview").file(txt("WhatsApp Sohbeti - Ali Veli.txt", CHAT))
			.with(xsrf())
			.cookie(agent.accessCookie()))
			.andExpect(jsonPath("$.title").value("Ali Veli"))
			.andExpect(jsonPath("$.messageCount").value(3))
			.andExpect(jsonPath("$.voiceMessageCount").value(1))
			.andExpect(jsonPath("$.participants[*].name", contains("Ali Veli", "Danışman")))
			.andExpect(jsonPath("$.candidates[*].customerId", contains(customer)));
		String byNumber = "12.03.2026 09:16 - +90 532 123 45 67: Merhaba\n";
		mvc.perform(multipart("/imports/whatsapp/preview").file(txt("_chat.txt", byNumber))
			.with(xsrf())
			.cookie(agent.accessCookie()))
			.andExpect(jsonPath("$.candidates[0].matchedBy").value("PHONE"));
		for (TestUser other : new TestUser[] { otherAgent, outsider }) {
			mvc.perform(multipart("/imports/whatsapp/preview").file(txt("_chat.txt", byNumber))
				.with(xsrf())
				.cookie(other.accessCookie())).andExpect(jsonPath("$.candidates", hasSize(0)));
		}
	}

	@Test
	void messagesLandInTheHistoryOnceAndVoiceMessagesAreTranscribed() throws Exception {
		byte[] zip = zip("WhatsApp Sohbeti - Ali Veli.txt", CHAT, "PTT-20260313-WA0001.opus", "Fiyatta pazarlık olur mu?");
		mvc.perform(multipart("/imports/whatsapp").file(new MockMultipartFile("file", "sohbet.zip", "application/zip", zip))
			.param("customerId", customer)
			.with(xsrf())
			.cookie(agent.accessCookie()))
			.andExpect(jsonPath("$.imported").value(3))
			.andExpect(jsonPath("$.voiceMessages").value(1));
		awaitTranscript();
		mvc.perform(get("/customers/" + customer + "/interactions").cookie(agent.accessCookie()))
			.andExpect(jsonPath("$[*].source", contains("WHATSAPP", "WHATSAPP", "WHATSAPP")))
			.andExpect(jsonPath("$[0].body").value("Fiyatta pazarlık olur mu?"))
			.andExpect(jsonPath("$[0].externalSender").value("Ali Veli"))
			.andExpect(jsonPath("$[2].body").value("Merhaba, Çukurambar'daki daire duruyor mu?"));
		// the description gets one summary line, never the messages or the transcript
		mvc.perform(get("/customers/" + customer).cookie(agent.accessCookie()))
			.andExpect(jsonPath("$.description").value(endsWith("WhatsApp içe aktarımı] 3 mesaj, 12.03.2026 – 13.03.2026")))
			.andExpect(jsonPath("$.description").value(not(org.hamcrest.Matchers.containsString("pazarlık"))));

		// the same chat again (as plain text this time, plus one new message) adds only the new one
		mvc.perform(multipart("/imports/whatsapp")
			.file(txt("WhatsApp Sohbeti - Ali Veli.txt", CHAT + "14.03.2026 10:00 - Ali Veli: Cumartesi uygun.\n"))
			.param("customerId", customer)
			.param("transcribeVoice", "false")
			.with(xsrf())
			.cookie(agent.accessCookie()))
			// the voice message is the same message whether it comes from the .zip or the .txt
			.andExpect(jsonPath("$.imported").value(1))
			.andExpect(jsonPath("$.alreadyThere").value(3));
	}

	@Test
	void repeatedMessagesInOneMinuteAreKeptAndStillImportOnce() throws Exception {
		String chat = """
				12.03.2026 09:16 - Ali Veli: Tamam
				12.03.2026 09:16 - Ali Veli: Tamam
				""";
		for (int expected : new int[] { 2, 0 }) {
			mvc.perform(multipart("/imports/whatsapp").file(txt("_chat.txt", chat))
				.param("customerId", customer)
				.with(xsrf())
				.cookie(agent.accessCookie()))
				.andExpect(jsonPath("$.imported").value(expected));
		}
		mvc.perform(get("/customers/" + customer + "/interactions").cookie(agent.accessCookie()))
			.andExpect(jsonPath("$[*].body", contains("Tamam", "Tamam")));
	}

	@Test
	void anUnreadableVoiceMessageCanBeTypedByHand() throws Exception {
		FakeSpeechToText.failing = true;
		byte[] zip = zip("_chat.txt", "13.03.2026 18:02 - Ali Veli: PTT-20260313-WA0001.opus (dosya ekli)\n",
				"PTT-20260313-WA0001.opus", "FAIL");
		mvc.perform(multipart("/imports/whatsapp").file(new MockMultipartFile("file", "sohbet.zip", "application/zip", zip))
			.param("customerId", customer)
			.with(xsrf())
			.cookie(agent.accessCookie())).andExpect(status().isOk());
		awaitTranscript();
		String id = JsonPath.read(mvc.perform(get("/customers/" + customer + "/interactions").cookie(agent.accessCookie()))
			.andReturn().getResponse().getContentAsString(), "$[0].id");
		mvc.perform(put("/customers/" + customer + "/interactions/" + id).with(xsrf())
			.cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"body\":\"Fiyatı sordu\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.body").value("Fiyatı sordu"));
		// once written it is a message like the others
		mvc.perform(put("/customers/" + customer + "/interactions/" + id).with(xsrf())
			.cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"body\":\"başka\"}")).andExpect(status().isBadRequest());
	}

	@Test
	void importedMessagesCannotBeEditedAndOthersCannotImport() throws Exception {
		mvc.perform(multipart("/imports/whatsapp").file(txt("_chat.txt", CHAT))
			.param("customerId", customer)
			.param("transcribeVoice", "false")
			.with(xsrf())
			.cookie(agent.accessCookie())).andExpect(status().isOk());
		String id = JsonPath.read(mvc.perform(get("/customers/" + customer + "/interactions").cookie(agent.accessCookie()))
			.andReturn().getResponse().getContentAsString(), "$[0].id");
		mvc.perform(put("/customers/" + customer + "/interactions/" + id).with(xsrf())
			.cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"body\":\"değiştirildi\"}")).andExpect(status().isBadRequest());
		for (TestUser other : new TestUser[] { otherAgent, outsider }) {
			mvc.perform(multipart("/imports/whatsapp").file(txt("_chat.txt", CHAT))
				.param("customerId", customer)
				.with(xsrf())
				.cookie(other.accessCookie())).andExpect(status().isNotFound());
		}
	}

	private static MockMultipartFile txt(String name, String content) {
		return new MockMultipartFile("file", name, "text/plain", content.getBytes(StandardCharsets.UTF_8));
	}

	private static byte[] zip(String chatName, String chat, String audioName, String audioContent) throws Exception {
		var bytes = new ByteArrayOutputStream();
		try (var zip = new ZipOutputStream(bytes)) {
			zip.putNextEntry(new ZipEntry(chatName));
			zip.write(chat.getBytes(StandardCharsets.UTF_8));
			zip.putNextEntry(new ZipEntry(audioName));
			zip.write(audioContent.getBytes(StandardCharsets.UTF_8));
		}
		return bytes.toByteArray();
	}

	private void awaitTranscript() throws Exception {
		Instant deadline = Instant.now().plus(Duration.ofSeconds(45));
		while (Instant.now().isBefore(deadline)) {
			String json = mvc.perform(get("/customers/" + customer + "/interactions").cookie(agent.accessCookie()))
				.andReturn().getResponse().getContentAsString();
			List<String> pending = JsonPath.read(json, "$[?(@.transcriptStatus == 'PENDING')].id");
			if (pending.isEmpty()) {
				return;
			}
			Thread.sleep(250);
		}
		throw new AssertionError("voice message not transcribed");
	}

}
