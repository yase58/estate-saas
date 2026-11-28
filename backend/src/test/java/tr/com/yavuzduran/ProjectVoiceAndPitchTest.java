package tr.com.yavuzduran;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static tr.com.yavuzduran.support.Fixtures.xsrf;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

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
import tr.com.yavuzduran.tenant.TenantContext;
import tr.com.yavuzduran.user.Role;
import tr.com.yavuzduran.voice.TranscribeSubjectVoiceNote;
import tr.com.yavuzduran.voice.TranscribeSubjectVoiceNoteHandler;
import tr.com.yavuzduran.voice.VoiceNoteRetention;

/** Spoken project descriptions and template pitch texts (#8). */
@IntegrationTest
class ProjectVoiceAndPitchTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	Fixtures fixtures;

	@Autowired
	TranscribeSubjectVoiceNoteHandler handler;

	@Autowired
	VoiceNoteRetention retention;

	UUID office;

	TestUser admin;

	TestUser agent;

	TestUser outsider;

	String projectId;

	@BeforeEach
	void setUp() throws Exception {
		FakeSpeechToText.failing = true;
		office = fixtures.office("Anlatım Ofisi");
		admin = fixtures.user(office, Role.TENANT_ADMIN);
		agent = fixtures.user(office, Role.AGENT);
		outsider = fixtures.user(fixtures.office("Dış"), Role.TENANT_ADMIN);
		projectId = JsonPath.read(mvc.perform(post("/projects").with(xsrf())
			.cookie(admin.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"name\":\"Cuse 1070\",\"category\":\"RESIDENTIAL\",\"location\":\"İncek / Ankara\","
					+ "\"roomTypes\":[\"2+1\",\"3+1\"],\"priceMin\":6450000,\"priceMax\":14900000,"
					+ "\"deliveryDate\":\"2027-09-30\",\"highlights\":\"Havuz\\n- Otopark\"}"))
			.andReturn()
			.getResponse()
			.getContentAsString(), "$.id");
		mvc.perform(put("/projects/" + projectId + "/description").with(xsrf())
			.cookie(admin.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"description\":\"Elle yazılan.\"}"));
	}

	@Test
	void spokenDescriptionIsAppendedToTheProject() throws Exception {
		String id = upload(agent, "Her dairede iki balkon var.");
		await(id, "DONE");
		mvc.perform(get("/projects/" + projectId).cookie(agent.accessCookie()))
			.andExpect(jsonPath("$.description").value(org.hamcrest.Matchers.startsWith("Elle yazılan.\n\n[")))
			.andExpect(jsonPath("$.description").value(endsWith(", Sesli anlatım] Her dairede iki balkon var.")));
		mvc.perform(get("/projects/" + projectId + "/voice-notes/" + id + "/audio").cookie(admin.accessCookie()))
			.andExpect(status().isOk());
	}

	@Test
	void failedTranscriptionCanBeRetriedOnce() throws Exception {
		String id = upload(agent, "FAIL ikinci denemede");
		await(id, "FAILED");
		FakeSpeechToText.failing = false;
		mvc.perform(post("/projects/" + projectId + "/voice-notes/" + id + "/retry").with(xsrf())
			.cookie(agent.accessCookie())).andExpect(status().isOk());
		await(id, "DONE");
		mvc.perform(post("/projects/" + projectId + "/voice-notes/" + id + "/retry").with(xsrf())
			.cookie(agent.accessCookie())).andExpect(status().isBadRequest());
	}

	@Test
	void otherOfficesCannotUseAProjectsVoiceNotes() throws Exception {
		String id = upload(agent, "Gizli bilgi");
		await(id, "DONE");
		mvc.perform(get("/projects/" + projectId + "/voice-notes").cookie(outsider.accessCookie()))
			.andExpect(status().isNotFound());
		mvc.perform(get("/projects/" + projectId + "/voice-notes/" + id + "/audio").cookie(outsider.accessCookie()))
			.andExpect(status().isNotFound());
		mvc.perform(multipart("/projects/" + projectId + "/voice-notes")
			.file(new MockMultipartFile("audio", "a.webm", "audio/webm", "x".getBytes()))
			.with(xsrf())
			.cookie(outsider.accessCookie())).andExpect(status().isNotFound());
		// a job run in another tenant finds nothing
		UUID other = outsider.tenantId();
		handler.run(new TranscribeSubjectVoiceNote(other, UUID.fromString(id)));
		assertThat(TenantContext.call(other, () -> retention.purge(Instant.now().plusSeconds(60)))).isZero();
		mvc.perform(get("/projects/" + projectId + "/voice-notes").cookie(agent.accessCookie()))
			.andExpect(jsonPath("$[0].hasAudio").value(true));
	}

	@Test
	void notesAreOnlyReachedThroughTheirOwnProjectAndOffice() throws Exception {
		String failed = upload(agent, "FAIL bekleyen");
		await(failed, "FAILED");
		mvc.perform(post("/projects/" + projectId + "/voice-notes/" + failed + "/retry").with(xsrf())
			.cookie(outsider.accessCookie())).andExpect(status().isNotFound());
		String other = JsonPath.read(mvc.perform(post("/projects").with(xsrf())
			.cookie(admin.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"name\":\"Başka\",\"category\":\"LAND\"}")).andReturn().getResponse().getContentAsString(), "$.id");
		mvc.perform(get("/projects/" + other + "/voice-notes/" + failed + "/audio").cookie(agent.accessCookie()))
			.andExpect(status().isNotFound());
		mvc.perform(post("/projects/" + other + "/voice-notes/" + failed + "/retry").with(xsrf())
			.cookie(agent.accessCookie())).andExpect(status().isNotFound());
		mvc.perform(get("/projects/" + projectId + "/voice-notes").cookie(agent.accessCookie()))
			.andExpect(jsonPath("$[0].transcriptStatus").value("FAILED"));
	}

	@Test
	void retentionRemovesOldRecordingsButKeepsTheText() throws Exception {
		String id = upload(agent, "Eski kayıt");
		await(id, "DONE");
		assertThat(TenantContext.call(office, () -> retention.purge(Instant.now().plusSeconds(60)))).isEqualTo(1);
		mvc.perform(get("/projects/" + projectId + "/voice-notes").cookie(agent.accessCookie()))
			.andExpect(jsonPath("$[0].hasAudio").value(false))
			.andExpect(jsonPath("$[0].transcript").value("Eski kayıt"));
	}

	@Test
	void deletingAProjectRemovesItsVoiceNotes() throws Exception {
		String id = upload(agent, "Silinecek");
		await(id, "DONE");
		mvc.perform(delete("/projects/" + projectId).with(xsrf()).cookie(admin.accessCookie()))
			.andExpect(status().isNoContent());
		mvc.perform(get("/projects/" + projectId + "/voice-notes").cookie(admin.accessCookie()))
			.andExpect(status().isNotFound());
	}

	@Test
	void defaultTemplateFillsProjectFieldsAndDropsEmptyLines() throws Exception {
		String text = JsonPath.read(mvc.perform(get("/projects/" + projectId + "/pitch").cookie(agent.accessCookie()))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString(StandardCharsets.UTF_8), "$.text");
		assertThat(text).startsWith("🏢 Cuse 1070\n📍 İncek / Ankara\n🛏 Daire tipleri: 2+1, 3+1\n")
			.contains("💰 6.450.000 TL – 14.900.000 TL")
			.contains("🔑 Teslim: Eylül 2027")
			.contains("• Havuz\n• Otopark")
			.doesNotContain("Ödeme:")
			.endsWith("Test AGENT");
	}

	@Test
	void officesDefineTheirOwnTemplatesAndOnlyAdminsEditThem() throws Exception {
		// the first look at the templates creates the office's default one
		mvc.perform(get("/pitch-templates").cookie(admin.accessCookie())).andExpect(jsonPath("$", hasSize(1)));
		String body = "{\"name\":\"Kısa\",\"body\":\"{project_name}: {price_range} {unknown}\\n{payment_plan}\"}";
		mvc.perform(post("/pitch-templates").with(xsrf())
			.cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content(body)).andExpect(status().isForbidden());
		String id = JsonPath.read(mvc.perform(post("/pitch-templates").with(xsrf())
			.cookie(admin.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content(body)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
		mvc.perform(get("/projects/" + projectId + "/pitch").param("templateId", id).cookie(agent.accessCookie()))
			.andExpect(jsonPath("$.text").value("Cuse 1070: 6.450.000 TL – 14.900.000 TL {unknown}"));

		mvc.perform(get("/pitch-templates").cookie(agent.accessCookie())).andExpect(jsonPath("$", hasSize(2)));
		mvc.perform(get("/pitch-templates").cookie(outsider.accessCookie())).andExpect(jsonPath("$", hasSize(1)));
		mvc.perform(get("/projects/" + projectId + "/pitch").param("templateId", id).cookie(outsider.accessCookie()))
			.andExpect(status().isNotFound());
		mvc.perform(put("/pitch-templates/" + id).with(xsrf())
			.cookie(outsider.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content(body)).andExpect(status().isNotFound());
		mvc.perform(delete("/pitch-templates/" + id).with(xsrf()).cookie(outsider.accessCookie()))
			.andExpect(status().isNotFound());
		mvc.perform(get("/pitch-templates").cookie(admin.accessCookie())).andExpect(jsonPath("$", hasSize(2)));
		// the project lookup alone is isolated (outsider's own default template)
		mvc.perform(get("/projects/" + projectId + "/pitch").cookie(outsider.accessCookie()))
			.andExpect(status().isNotFound());
		mvc.perform(delete("/pitch-templates/" + id).with(xsrf()).cookie(admin.accessCookie()))
			.andExpect(status().isNoContent());
		String last = JsonPath.<List<String>>read(mvc.perform(get("/pitch-templates").cookie(admin.accessCookie()))
			.andReturn()
			.getResponse()
			.getContentAsString(), "$[*].id").get(0);
		mvc.perform(delete("/pitch-templates/" + last).with(xsrf()).cookie(admin.accessCookie()))
			.andExpect(status().isBadRequest());
	}

	private String upload(TestUser user, String content) throws Exception {
		return JsonPath.read(mvc.perform(multipart("/projects/" + projectId + "/voice-notes")
			.file(new MockMultipartFile("audio", "a.webm", "audio/webm;codecs=opus",
					content.getBytes(StandardCharsets.UTF_8)))
			.with(xsrf())
			.cookie(user.accessCookie()))
			.andExpect(status().isCreated())
			.andReturn()
			.getResponse()
			.getContentAsString(), "$.id");
	}

	private void await(String id, String expected) throws Exception {
		Instant deadline = Instant.now().plus(Duration.ofSeconds(45));
		String status = null;
		while (Instant.now().isBefore(deadline)) {
			String json = mvc.perform(get("/projects/" + projectId + "/voice-notes").cookie(agent.accessCookie()))
				.andReturn()
				.getResponse()
				.getContentAsString();
			var matches = JsonPath.<List<String>>read(json, "$[?(@.id == '" + id + "')].transcriptStatus");
			status = matches.isEmpty() ? null : matches.get(0);
			if (expected.equals(status)) {
				return;
			}
			Thread.sleep(250);
		}
		throw new AssertionError("voice note " + id + " stayed " + status + ", expected " + expected);
	}

}
