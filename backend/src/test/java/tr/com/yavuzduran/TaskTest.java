package tr.com.yavuzduran;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static tr.com.yavuzduran.support.Fixtures.xsrf;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import com.jayway.jsonpath.JsonPath;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import tr.com.yavuzduran.support.Fixtures;
import tr.com.yavuzduran.support.Fixtures.TestUser;
import tr.com.yavuzduran.support.IntegrationTest;
import tr.com.yavuzduran.user.Role;

/** Follow-up tasks and the today/tomorrow agenda (#5). */
@IntegrationTest
class TaskTest {

	static final ZoneId ISTANBUL = ZoneId.of("Europe/Istanbul");

	@Autowired
	MockMvc mvc;

	@Autowired
	Fixtures fixtures;

	TestUser admin;

	TestUser agent;

	TestUser otherAgent;

	String customerId;

	Instant startOfToday;

	@BeforeEach
	void setUp() throws Exception {
		var office = fixtures.office("Görev");
		admin = fixtures.user(office, Role.TENANT_ADMIN);
		agent = fixtures.user(office, Role.AGENT);
		otherAgent = fixtures.user(office, Role.AGENT);
		customerId = JsonPath.read(mvc.perform(post("/customers").with(xsrf())
			.cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"fullName\":\"Görevli Müşteri\",\"phone\":\"0532 999 88 77\",\"temperature\":\"HOT\","
					+ "\"score\":70,\"tags\":[\"Deniz Konutları\"]}"))
			.andReturn()
			.getResponse()
			.getContentAsString(), "$.id");
		startOfToday = LocalDate.now(ISTANBUL).atStartOfDay(ISTANBUL).toInstant();
	}

	@Test
	void agendaGroupsOpenTasksByIstanbulDay() throws Exception {
		task(agent, customerId, "Gecikmiş arama", startOfToday.minus(Duration.ofDays(2)));
		task(agent, customerId, "Bugün ara", startOfToday.plus(Duration.ofMinutes(1)));
		task(agent, customerId, "Yarın 10:00", startOfToday.plus(Duration.ofHours(34)));
		task(agent, null, "Haftaya genel hatırlatma", startOfToday.plus(Duration.ofDays(5)));
		task(agent, customerId, "Çok ileride", startOfToday.plus(Duration.ofDays(30)));

		mvc.perform(get("/tasks/agenda").cookie(agent.accessCookie()))
			.andExpect(jsonPath("$.overdue[*].title", Matchers.contains("Gecikmiş arama")))
			.andExpect(jsonPath("$.todayTasks[*].title", Matchers.contains("Bugün ara")))
			.andExpect(jsonPath("$.todayTasks[0].customerName").value("Görevli Müşteri"))
			.andExpect(jsonPath("$.todayTasks[0].customerPhone").value("+905329998877"))
			.andExpect(jsonPath("$.todayTasks[0].customerTags[0]").value("Deniz Konutları"))
			.andExpect(jsonPath("$.tomorrow[*].title", Matchers.contains("Yarın 10:00")))
			.andExpect(jsonPath("$.later[*].title", Matchers.contains("Haftaya genel hatırlatma")));
		mvc.perform(get("/tasks/agenda").cookie(otherAgent.accessCookie()))
			.andExpect(jsonPath("$.todayTasks").isEmpty())
			.andExpect(jsonPath("$.overdue").isEmpty());
	}

	@Test
	void doneAndPostponedTasksMoveOutOfToday() throws Exception {
		String id = task(agent, customerId, "Bugün ara", startOfToday.plus(Duration.ofMinutes(1)));
		mvc.perform(put("/tasks/" + id).with(xsrf())
			.cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"title\":\"Bugün ara\",\"dueAt\":\"" + startOfToday.plus(Duration.ofHours(34)) + "\"}"))
			.andExpect(status().isOk());
		mvc.perform(get("/tasks/agenda").cookie(agent.accessCookie()))
			.andExpect(jsonPath("$.todayTasks").isEmpty())
			.andExpect(jsonPath("$.tomorrow[0].id").value(id));
		mvc.perform(post("/tasks/" + id + "/done").with(xsrf()).cookie(agent.accessCookie()))
			.andExpect(jsonPath("$.doneAt").isNotEmpty());
		mvc.perform(get("/tasks/agenda").cookie(agent.accessCookie())).andExpect(jsonPath("$.tomorrow").isEmpty());
		mvc.perform(post("/tasks/" + id + "/reopen").with(xsrf()).cookie(agent.accessCookie()))
			.andExpect(jsonPath("$.doneAt").doesNotExist());
	}

	@Test
	void tasksAreVisibleToTheirAssigneeAndTheOfficeAdminOnly() throws Exception {
		String id = task(agent, customerId, "Özel", startOfToday.plus(Duration.ofMinutes(1)));
		var outsider = fixtures.user(fixtures.office("Dış"), Role.TENANT_ADMIN);
		for (TestUser user : new TestUser[] { otherAgent, outsider }) {
			mvc.perform(post("/tasks/" + id + "/done").with(xsrf()).cookie(user.accessCookie()))
				.andExpect(status().isNotFound());
			mvc.perform(delete("/tasks/" + id).with(xsrf()).cookie(user.accessCookie()))
				.andExpect(status().isNotFound());
			mvc.perform(post("/tasks").with(xsrf())
				.cookie(user.accessCookie())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"customerId\":\"" + customerId + "\",\"title\":\"x\",\"dueAt\":\"" + startOfToday + "\"}"))
				.andExpect(status().isNotFound());
			mvc.perform(get("/customers/" + customerId + "/tasks").cookie(user.accessCookie()))
				.andExpect(status().isNotFound());
		}
		mvc.perform(get("/customers/" + customerId + "/tasks").cookie(admin.accessCookie()))
			.andExpect(jsonPath("$[0].id").value(id));
		mvc.perform(post("/tasks/" + id + "/done").with(xsrf()).cookie(admin.accessCookie()))
			.andExpect(status().isOk());
	}

	@Test
	void quickStatusUpdateFollowsCustomerVisibility() throws Exception {
		mvc.perform(put("/customers/" + customerId + "/status").with(xsrf())
			.cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"temperature\":\"POSITIVE\",\"score\":90}"))
			.andExpect(jsonPath("$.temperature").value("POSITIVE"))
			.andExpect(jsonPath("$.score").value(90))
			.andExpect(jsonPath("$.tags[0]").value("Deniz Konutları"));
		mvc.perform(put("/customers/" + customerId + "/status").with(xsrf())
			.cookie(otherAgent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"temperature\":\"COLD\",\"score\":0}"))
			.andExpect(status().isNotFound());
	}

	private String task(TestUser user, String customer, String title, Instant dueAt) throws Exception {
		String body = "{" + (customer == null ? "" : "\"customerId\":\"" + customer + "\",") + "\"title\":\"" + title
				+ "\",\"dueAt\":\"" + dueAt + "\"}";
		return JsonPath.read(mvc.perform(post("/tasks").with(xsrf())
			.cookie(user.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content(body))
			.andExpect(status().isCreated())
			.andReturn()
			.getResponse()
			.getContentAsString(), "$.id");
	}


	@Test
	void othersCannotEditReopenOrSeeTasksAndRowsStayUnchanged() throws Exception {
		String id = task(agent, customerId, "Dokunulmaz", startOfToday.plus(Duration.ofMinutes(1)));
		var outsider = fixtures.user(fixtures.office("Dış2"), Role.TENANT_ADMIN);
		for (TestUser user : new TestUser[] { otherAgent, outsider }) {
			mvc.perform(put("/tasks/" + id).with(xsrf())
				.cookie(user.accessCookie())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"title\":\"ele geçirildi\",\"dueAt\":\"" + startOfToday + "\"}"))
				.andExpect(status().isNotFound());
			mvc.perform(post("/tasks/" + id + "/reopen").with(xsrf()).cookie(user.accessCookie()))
				.andExpect(status().isNotFound());
			mvc.perform(post("/tasks/" + id + "/done").with(xsrf()).cookie(user.accessCookie()))
				.andExpect(status().isNotFound());
			mvc.perform(delete("/tasks/" + id).with(xsrf()).cookie(user.accessCookie()))
				.andExpect(status().isNotFound());
		}
		mvc.perform(get("/tasks/agenda").cookie(outsider.accessCookie()))
			.andExpect(jsonPath("$.overdue").isEmpty())
			.andExpect(jsonPath("$.todayTasks").isEmpty())
			.andExpect(jsonPath("$.tomorrow").isEmpty())
			.andExpect(jsonPath("$.later").isEmpty());
		// the agenda shows only the caller's own tasks, also for the admin
		mvc.perform(get("/tasks/agenda").cookie(admin.accessCookie())).andExpect(jsonPath("$.todayTasks").isEmpty());
		mvc.perform(get("/tasks/agenda").cookie(agent.accessCookie()))
			.andExpect(jsonPath("$.todayTasks[0].id").value(id))
			.andExpect(jsonPath("$.todayTasks[0].title").value("Dokunulmaz"))
			.andExpect(jsonPath("$.todayTasks[0].doneAt").doesNotExist());

		mvc.perform(put("/customers/" + customerId + "/status").with(xsrf())
			.cookie(outsider.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"temperature\":\"COLD\",\"score\":0}"))
			.andExpect(status().isNotFound());
		mvc.perform(get("/customers/" + customerId).cookie(agent.accessCookie()))
			.andExpect(jsonPath("$.temperature").value("HOT"))
			.andExpect(jsonPath("$.score").value(70));
	}

	@Test
	void openTasksFollowTheCustomerWhenReassigned() throws Exception {
		String open = task(agent, customerId, "Açık takip", startOfToday.plus(Duration.ofMinutes(1)));
		String done = task(agent, customerId, "Bitmiş", startOfToday.plus(Duration.ofMinutes(2)));
		mvc.perform(post("/tasks/" + done + "/done").with(xsrf()).cookie(agent.accessCookie()))
			.andExpect(status().isOk());

		mvc.perform(put("/customers/" + customerId).with(xsrf())
			.cookie(admin.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"fullName\":\"Görevli Müşteri\",\"phone\":\"0532 999 88 77\",\"temperature\":\"HOT\","
					+ "\"score\":70,\"tags\":[\"Deniz Konutları\"],\"ownerUserId\":\"" + otherAgent.id() + "\"}"))
			.andExpect(status().isOk());

		mvc.perform(get("/tasks/agenda").cookie(agent.accessCookie())).andExpect(jsonPath("$.todayTasks").isEmpty());
		mvc.perform(get("/customers/" + customerId + "/tasks").cookie(agent.accessCookie()))
			.andExpect(status().isNotFound());
		mvc.perform(get("/tasks/agenda").cookie(otherAgent.accessCookie()))
			.andExpect(jsonPath("$.todayTasks[*].id", Matchers.contains(open)))
			.andExpect(jsonPath("$.todayTasks[0].customerName").value("Görevli Müşteri"));
	}

}
