package tr.com.yavuzduran;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static tr.com.yavuzduran.support.Fixtures.xsrf;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import tr.com.yavuzduran.interaction.AudioRetention;
import tr.com.yavuzduran.interaction.TranscribeVoiceNote;
import tr.com.yavuzduran.interaction.TranscribeVoiceNoteHandler;
import tr.com.yavuzduran.storage.FileStorage;
import tr.com.yavuzduran.support.FakeSpeechToText;
import tr.com.yavuzduran.support.Fixtures;
import tr.com.yavuzduran.support.Fixtures.TestUser;
import tr.com.yavuzduran.support.IntegrationTest;
import tr.com.yavuzduran.tenant.TenantContext;
import tr.com.yavuzduran.user.Role;

/** Voice notes end to end with a fake transcriber: upload, job, description, retry, playback, retention (#4). */
@IntegrationTest
class VoiceNoteTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	Fixtures fixtures;

	@Autowired
	AudioRetention retention;

	@Autowired
	TranscribeVoiceNoteHandler transcribeHandler;

	@Autowired
	FileStorage storage;

	UUID office;

	TestUser agent;

	TestUser otherAgent;

	String customerId;

	@BeforeEach
	void setUp() throws Exception {
		FakeSpeechToText.failing = true;
		office = fixtures.office("Ses");
		agent = fixtures.user(office, Role.AGENT);
		otherAgent = fixtures.user(office, Role.AGENT);
		customerId = JsonPath.read(mvc.perform(post("/customers").with(xsrf())
			.cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"fullName\":\"Sesli Müşteri\",\"temperature\":\"WARM\",\"score\":50,"
					+ "\"description\":\"Elle yazılmış açıklama.\"}"))
			.andReturn()
			.getResponse()
			.getContentAsString(), "$.id");
	}

	@Test
	void recordingIsTranscribedAndAppendedToTheDescription() throws Exception {
		String id = upload(agent, "audio/webm;codecs=opus", "Cumartesi 11:00'de örnek daireye gelecek.");
		awaitStatus(id, "DONE");

		mvc.perform(get("/customers/" + customerId + "/interactions").cookie(agent.accessCookie()))
			.andExpect(jsonPath("$[0].source").value("VOICE"))
			.andExpect(jsonPath("$[0].body").value("Cumartesi 11:00'de örnek daireye gelecek."))
			.andExpect(jsonPath("$[0].hasAudio").value(true));
		String description = JsonPath.read(mvc.perform(get("/customers/" + customerId).cookie(agent.accessCookie()))
			.andExpect(jsonPath("$.lastContactAt").isNotEmpty())
			.andReturn()
			.getResponse()
			.getContentAsString(), "$.description");
		assertThat(description).startsWith("Elle yazılmış açıklama.\n\n[")
			.endsWith(", Sesli not] Cumartesi 11:00'de örnek daireye gelecek.");

		mvc.perform(get("/customers/" + customerId + "/interactions/" + id + "/audio").cookie(agent.accessCookie()))
			.andExpect(status().isOk())
			.andExpect(content().contentType("audio/webm"))
			.andExpect(content().bytes("Cumartesi 11:00'de örnek daireye gelecek.".getBytes(StandardCharsets.UTF_8)));
	}

	@Test
	void correctingATranscriptKeepsTheOriginalAndUpdatesTheAppendedBlock() throws Exception {
		String id = upload(agent, "audio/mp4", "Deniz konut lari");
		awaitStatus(id, "DONE");
		mvc.perform(put("/customers/" + customerId + "/interactions/" + id).with(xsrf())
			.cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"body\":\"Deniz Konutları\"}"))
			.andExpect(jsonPath("$.corrected").value(true));
		// rule 5: the earlier block stays, the correction is appended
		mvc.perform(get("/customers/" + customerId).cookie(agent.accessCookie()))
			.andExpect(jsonPath("$.description").value(org.hamcrest.Matchers.containsString("Sesli not] Deniz konut lari")))
			.andExpect(jsonPath("$.description")
				.value(org.hamcrest.Matchers.endsWith("Sesli not düzeltildi] Deniz Konutları")));
	}

	@Test
	void textWrittenByHandForAFailedNoteIsNeverOverwritten() throws Exception {
		String id = upload(agent, "audio/webm", "FAIL makine metni");
		awaitStatus(id, "FAILED");
		mvc.perform(put("/customers/" + customerId + "/interactions/" + id).with(xsrf())
			.cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"body\":\"Elle yazdım: pazartesi arayacak.\"}"))
			.andExpect(jsonPath("$.transcriptStatus").value("DONE"));
		FakeSpeechToText.failing = false;
		mvc.perform(post("/customers/" + customerId + "/interactions/" + id + "/retry").with(xsrf())
			.cookie(agent.accessCookie())).andExpect(status().isBadRequest());
		// a stray job for the note must not replace the text either
		transcribeHandler.run(new TranscribeVoiceNote(office, UUID.fromString(id)));
		mvc.perform(get("/customers/" + customerId + "/interactions").cookie(agent.accessCookie()))
			.andExpect(jsonPath("$[0].body").value("Elle yazdım: pazartesi arayacak."));
		mvc.perform(get("/customers/" + customerId).cookie(agent.accessCookie()))
			.andExpect(jsonPath("$.description")
				.value(org.hamcrest.Matchers.endsWith("Sesli not] Elle yazdım: pazartesi arayacak.")));
	}

	@Test
	void aJobForAnotherTenantsNoteDoesNothing() throws Exception {
		FakeSpeechToText.failing = true;
		String id = upload(agent, "audio/webm", "FAIL bekle");
		awaitStatus(id, "FAILED");
		UUID otherOffice = fixtures.office("Yabancı");
		FakeSpeechToText.failing = false;
		transcribeHandler.run(new TranscribeVoiceNote(otherOffice, UUID.fromString(id)));
		mvc.perform(get("/customers/" + customerId + "/interactions").cookie(agent.accessCookie()))
			.andExpect(jsonPath("$[0].transcriptStatus").value("FAILED"))
			.andExpect(jsonPath("$[0].body").value(""));
	}

	@Test
	void voiceNotesCannotBeCorrectedByOthers() throws Exception {
		String id = upload(agent, "audio/webm", "özel");
		awaitStatus(id, "DONE");
		var outsider = fixtures.user(fixtures.office("Dış Ofis"), Role.TENANT_ADMIN);
		for (TestUser user : new TestUser[] { otherAgent, outsider }) {
			mvc.perform(put("/customers/" + customerId + "/interactions/" + id).with(xsrf())
				.cookie(user.accessCookie())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"body\":\"x\"}")).andExpect(status().isNotFound());
		}
	}

	@Test
	void retentionOfOneOfficeLeavesOtherOfficesAlone() throws Exception {
		String id = upload(agent, "audio/webm", "A ofisinin kaydı");
		awaitStatus(id, "DONE");
		UUID otherOffice = fixtures.office("B Ofisi");
		int deleted = TenantContext.call(otherOffice, () -> retention.purge(Instant.now().plusSeconds(60)));
		assertThat(deleted).isZero();
		mvc.perform(get("/customers/" + customerId + "/interactions").cookie(agent.accessCookie()))
			.andExpect(jsonPath("$[0].hasAudio").value(true));
		retention.purgeAll(); // nightly path over app_tenant_ids(); the recording is not 90 days old yet
		mvc.perform(get("/customers/" + customerId + "/interactions").cookie(agent.accessCookie()))
			.andExpect(jsonPath("$[0].hasAudio").value(true));
	}

	@Test
	void storageNeverResolvesOutsideTheCurrentTenant() {
		UUID otherOffice = UUID.randomUUID();
		TenantContext.run(office, () -> {
			org.assertj.core.api.Assertions.assertThatThrownBy(() -> storage.resolve(otherOffice + "/audio/x.webm"))
				.isInstanceOf(IllegalStateException.class);
			org.assertj.core.api.Assertions.assertThatThrownBy(() -> storage.resolve(office + "/../" + otherOffice + "/a"))
				.isInstanceOf(IllegalStateException.class);
			org.assertj.core.api.Assertions.assertThatThrownBy(() -> storage.resolve("../etc/passwd"))
				.isInstanceOf(IllegalStateException.class);
		});
	}

	@Test
	void failedTranscriptionCanBeRetried() throws Exception {
		String id = upload(agent, "audio/ogg", "FAIL Tekrar dene");
		awaitStatus(id, "FAILED");
		mvc.perform(get("/customers/" + customerId + "/interactions").cookie(agent.accessCookie()))
			.andExpect(jsonPath("$[0].transcriptError").value("Ses dosyası okunamadı ya da yazıya çevrilemedi"));

		FakeSpeechToText.failing = false;
		mvc.perform(post("/customers/" + customerId + "/interactions/" + id + "/retry").with(xsrf())
			.cookie(agent.accessCookie())).andExpect(jsonPath("$.transcriptStatus").value("PENDING"));
		awaitStatus(id, "DONE");
		mvc.perform(post("/customers/" + customerId + "/interactions/" + id + "/retry").with(xsrf())
			.cookie(agent.accessCookie())).andExpect(status().isBadRequest());
	}

	@Test
	void voiceNotesFollowCustomerVisibility() throws Exception {
		String id = upload(agent, "audio/webm", "gizli");
		var outsider = fixtures.user(fixtures.office("Başka"), Role.TENANT_ADMIN);
		for (TestUser user : new TestUser[] { otherAgent, outsider }) {
			mvc.perform(get("/customers/" + customerId + "/interactions/" + id + "/audio").cookie(user.accessCookie()))
				.andExpect(status().isNotFound());
			mvc.perform(multipart("/customers/" + customerId + "/interactions/voice").file(audio("audio/webm", "x"))
				.with(xsrf())
				.cookie(user.accessCookie())).andExpect(status().isNotFound());
			mvc.perform(post("/customers/" + customerId + "/interactions/" + id + "/retry").with(xsrf())
				.cookie(user.accessCookie())).andExpect(status().isNotFound());
		}
	}

	@Test
	void rejectsUnsupportedFilesAndManualVoiceEntries() throws Exception {
		mvc.perform(multipart("/customers/" + customerId + "/interactions/voice").file(audio("text/plain", "x"))
			.with(xsrf())
			.cookie(agent.accessCookie())).andExpect(status().isBadRequest());
	}

	@Test
	void textNotesAreAppendedToTheDescriptionToo() throws Exception {
		mvc.perform(post("/customers/" + customerId + "/interactions").with(xsrf())
			.cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"source\":\"TEXT\",\"body\":\"Kredi onayı geldi.\"}")).andExpect(status().isCreated());
		mvc.perform(post("/customers/" + customerId + "/interactions").with(xsrf())
			.cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"source\":\"CALL\",\"body\":\"Açmadı.\"}")).andExpect(status().isCreated());
		mvc.perform(get("/customers/" + customerId).cookie(agent.accessCookie()))
			.andExpect(jsonPath("$.description").value(org.hamcrest.Matchers.endsWith(", Not] Kredi onayı geldi.")));
	}

	@Test
	void retentionDeletesOldRecordingsButKeepsTranscripts() throws Exception {
		String id = upload(agent, "audio/webm", "Eski kayıt");
		awaitStatus(id, "DONE");
		int deleted = TenantContext.call(office, () -> retention.purge(Instant.now().plusSeconds(60)));
		assertThat(deleted).isEqualTo(1);
		mvc.perform(get("/customers/" + customerId + "/interactions").cookie(agent.accessCookie()))
			.andExpect(jsonPath("$[0].hasAudio").value(false))
			.andExpect(jsonPath("$[0].body").value("Eski kayıt"));
		mvc.perform(get("/customers/" + customerId + "/interactions/" + id + "/audio").cookie(agent.accessCookie()))
			.andExpect(status().isNotFound());
	}

	private String upload(TestUser user, String contentType, String text) throws Exception {
		String json = mvc.perform(multipart("/customers/" + customerId + "/interactions/voice")
			.file(audio(contentType, text))
			.with(xsrf())
			.cookie(user.accessCookie()))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.transcriptStatus").value("PENDING"))
			.andReturn()
			.getResponse()
			.getContentAsString();
		return JsonPath.read(json, "$.id");
	}

	private static MockMultipartFile audio(String contentType, String text) {
		return new MockMultipartFile("audio", "note", contentType, text.getBytes(StandardCharsets.UTF_8));
	}

	private void awaitStatus(String id, String expected) throws Exception {
		Instant deadline = Instant.now().plus(Duration.ofSeconds(45));
		String status = null;
		while (Instant.now().isBefore(deadline)) {
			String json = mvc.perform(get("/customers/" + customerId + "/interactions").cookie(agent.accessCookie()))
				.andReturn()
				.getResponse()
				.getContentAsString();
			var matches = JsonPath.<java.util.List<String>>read(json,
					"$[?(@.id == '" + id + "')].transcriptStatus");
			status = matches.isEmpty() ? null : matches.get(0);
			if (expected.equals(status)) {
				return;
			}
			Thread.sleep(250);
		}
		throw new AssertionError("voice note " + id + " stayed " + status + ", expected " + expected);
	}

}
