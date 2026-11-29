package tr.com.yavuzduran;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static tr.com.yavuzduran.support.Fixtures.xsrf;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import tr.com.yavuzduran.support.Fixtures;
import tr.com.yavuzduran.support.Fixtures.TestUser;
import tr.com.yavuzduran.support.IntegrationTest;
import tr.com.yavuzduran.user.Role;

/** Calendar subscription feeds (#26). */
@IntegrationTest
class CalendarTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	Fixtures fixtures;

	TestUser admin;

	TestUser agent;

	TestUser otherAgent;

	TestUser outsider;

	@BeforeEach
	void setUp() {
		UUID office = fixtures.office("Takvim Ofis");
		admin = fixtures.user(office, Role.TENANT_ADMIN);
		agent = fixtures.user(office, Role.AGENT);
		otherAgent = fixtures.user(office, Role.AGENT);
		outsider = fixtures.user(fixtures.office("Başka Ofis"), Role.TENANT_ADMIN);
	}

	@Test
	void theFeedHoldsOnlyTheUsersOpenTasks() throws Exception {
		String customer = customer(agent, "Zeynep; Kaya, Yatırımcı");
		Instant due = Instant.now().plus(2, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MINUTES);
		task(agent, customer, "Daire gösterimi", due);
		String done = task(agent, null, "Bitmiş iş", due);
		mvc.perform(post("/tasks/" + done + "/done").with(xsrf()).cookie(agent.accessCookie()))
			.andExpect(status().isOk());
		task(agent, null, "Çok eski", Instant.now().minus(60, ChronoUnit.DAYS));
		task(otherAgent, null, "Başkasının işi", due);
		task(admin, null, "Yöneticinin işi", due);
		task(outsider, null, "Başka ofisin işi", due);

		mvc.perform(get("/calendar/feed").cookie(agent.accessCookie())).andExpect(jsonPath("$.path").isEmpty());
		String path = feedPath(agent);
		assertThat(path).startsWith("/api/calendar/ics/").endsWith(".ics");

		var response = mvc.perform(get(path.substring("/api".length())))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse();
		assertThat(response.getContentType()).startsWith("text/calendar");
		assertThat(response.getHeader("Cache-Control")).contains("no-store");
		String ics = response.getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
		String unfolded = ics.replace("\r\n ", "");
		assertThat(ics).startsWith("BEGIN:VCALENDAR\r\n").endsWith("END:VCALENDAR\r\n");
		assertThat(unfolded).contains("SUMMARY:Daire gösterimi – Zeynep\\; Kaya\\, Yatırımcı")
			.contains("URL:http://localhost/customers/" + customer)
			.contains("DTSTART:" + java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
				.withZone(java.time.ZoneOffset.UTC)
				.format(due))
			.doesNotContain("Bitmiş iş")
			.doesNotContain("Çok eski")
			.doesNotContain("Başkasının işi")
			.doesNotContain("Yöneticinin işi")
			.doesNotContain("Başka ofisin işi");
		// every line fits 75 octets
		for (String line : ics.split("\r\n")) {
			assertThat(line.getBytes(java.nio.charset.StandardCharsets.UTF_8).length).isLessThanOrEqualTo(75);
		}

		// each user sees only their own link
		mvc.perform(get("/calendar/feed").cookie(agent.accessCookie())).andExpect(jsonPath("$.path").value(path));
		mvc.perform(get("/calendar/feed").cookie(otherAgent.accessCookie())).andExpect(jsonPath("$.path").isEmpty());
	}

	@Test
	void renewingOrRevokingTheLinkStopsTheOldOne() throws Exception {
		String first = feedPath(agent).substring("/api".length());
		mvc.perform(get(first)).andExpect(status().isOk());
		String second = feedPath(agent).substring("/api".length());
		assertThat(second).isNotEqualTo(first);
		mvc.perform(get(first)).andExpect(status().isNotFound());
		mvc.perform(get(second)).andExpect(status().isOk());

		mvc.perform(delete("/calendar/feed").with(xsrf()).cookie(agent.accessCookie()))
			.andExpect(status().isNoContent());
		mvc.perform(get(second)).andExpect(status().isNotFound());
		mvc.perform(get("/calendar/ics/nonsense.ics")).andExpect(status().isNotFound());
		mvc.perform(get("/calendar/ics/" + "A".repeat(43) + ".ics")).andExpect(status().isNotFound());
	}

	@Test
	void aDeactivatedUsersLinkStopsWorking() throws Exception {
		String path = feedPath(agent).substring("/api".length());
		mvc.perform(get(path)).andExpect(status().isOk());
		mvc.perform(put("/users/" + agent.id()).with(xsrf())
			.cookie(admin.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"fullName\":\"Pasif\",\"role\":\"AGENT\",\"active\":false}")).andExpect(status().isOk());
		mvc.perform(get(path)).andExpect(status().isNotFound());
	}

	@Test
	void managingTheLinkNeedsALogin() throws Exception {
		mvc.perform(get("/calendar/feed")).andExpect(status().isUnauthorized());
		mvc.perform(post("/calendar/feed").with(xsrf())).andExpect(status().isUnauthorized());
	}

	private String feedPath(TestUser user) throws Exception {
		return JsonPath.read(mvc.perform(post("/calendar/feed").with(xsrf()).cookie(user.accessCookie()))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString(), "$.path");
	}

	private String customer(TestUser user, String name) throws Exception {
		return JsonPath.read(mvc.perform(post("/customers").with(xsrf())
			.cookie(user.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"fullName\":\"" + name + "\",\"temperature\":\"WARM\",\"score\":10}"))
			.andExpect(status().isCreated())
			.andReturn()
			.getResponse()
			.getContentAsString(), "$.id");
	}

	private String task(TestUser user, String customerId, String title, Instant due) throws Exception {
		String customer = customerId == null ? "" : "\"customerId\":\"" + customerId + "\",";
		return JsonPath.read(mvc.perform(post("/tasks").with(xsrf())
			.cookie(user.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{" + customer + "\"title\":\"" + title + "\",\"dueAt\":\"" + due + "\"}"))
			.andExpect(status().isCreated())
			.andReturn()
			.getResponse()
			.getContentAsString(), "$.id");
	}

}
