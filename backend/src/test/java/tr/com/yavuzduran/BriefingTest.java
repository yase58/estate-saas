package tr.com.yavuzduran;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static tr.com.yavuzduran.support.Fixtures.xsrf;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import tr.com.yavuzduran.briefing.BriefingTestAccess;
import tr.com.yavuzduran.support.Fixtures;
import tr.com.yavuzduran.support.Fixtures.TestUser;
import tr.com.yavuzduran.support.IntegrationTest;
import tr.com.yavuzduran.tenant.TenantContext;
import tr.com.yavuzduran.user.Role;

/** Morning briefing, cooling-customer follow-ups, office setting and push subscriptions (#18). */
@IntegrationTest
class BriefingTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	Fixtures fixtures;

	@Autowired
	BriefingTestAccess morning;

	TestUser admin;

	TestUser agent;

	TestUser otherAgent;

	String hot;

	@BeforeEach
	void setUp() throws Exception {
		UUID office = fixtures.office("Sabah");
		admin = fixtures.user(office, Role.TENANT_ADMIN);
		agent = fixtures.user(office, Role.AGENT);
		otherAgent = fixtures.user(office, Role.AGENT);
		hot = customer(agent, "Sıcak Müşteri", "HOT");
		String warm = customer(agent, "Ilık Müşteri", "WARM");
		contactedDaysAgo(hot, 10);
		contactedDaysAgo(warm, 30);
	}

	@Test
	void coolingHotCustomersGetOneFollowUpAndShowInTheBriefing() throws Exception {
		mvc.perform(get("/briefing").cookie(agent.accessCookie()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.cooling[*].fullName", org.hamcrest.Matchers.contains("Sıcak Müşteri")))
			.andExpect(jsonPath("$.cooling[0].days").value(10))
			.andExpect(jsonPath("$.coolingAfterDays").value(7));
		mvc.perform(get("/briefing").cookie(otherAgent.accessCookie())).andExpect(jsonPath("$.cooling").isEmpty());

		TenantContext.run(agent.tenantId(), morning::run);
		TenantContext.run(agent.tenantId(), morning::run);
		String tasks = mvc.perform(get("/customers/" + hot + "/tasks").cookie(agent.accessCookie()))
			.andReturn().getResponse().getContentAsString();
		List<String> titles = JsonPath.read(tasks, "$[*].title");
		assertThat(titles).hasSize(1).allMatch(t -> t.startsWith("Soğumadan arayın"));
		mvc.perform(get("/briefing").cookie(agent.accessCookie()))
			.andExpect(jsonPath("$.today[*].title", hasItem(titles.getFirst())));
	}

	@Test
	void theOfficeAdminSetsTheDays() throws Exception {
		mvc.perform(put("/office/settings").with(xsrf())
			.cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"coolingAlertDays\":20}")).andExpect(status().isNotFound());
		mvc.perform(put("/office/settings").with(xsrf())
			.cookie(admin.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"coolingAlertDays\":20}")).andExpect(jsonPath("$.coolingAlertDays").value(20));
		mvc.perform(get("/briefing").cookie(agent.accessCookie()))
			.andExpect(jsonPath("$.cooling").isEmpty())
			.andExpect(jsonPath("$.coolingAfterDays").value(20));
		// another office keeps its own setting
		var outsider = fixtures.user(fixtures.office("Diğer"), Role.TENANT_ADMIN);
		mvc.perform(get("/office/settings").cookie(outsider.accessCookie()))
			.andExpect(jsonPath("$.coolingAlertDays").value(7));
	}

	@Test
	void browsersSubscribeAndOnlyTheirUserRemovesThem() throws Exception {
		String endpoint = "https://fcm.googleapis.com/fcm/send/" + UUID.randomUUID();
		String body = "{\"endpoint\":\"" + endpoint + "\",\"p256dh\":\"" + "B".repeat(87) + "\",\"auth\":\"YWJjZGVmZ2hpamtsbW5vcA\"}";
		mvc.perform(post("/push/subscriptions").with(xsrf())
			.cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content(body.replace("https://", "http://"))).andExpect(status().isBadRequest());
		// only real push services: no posting to internal addresses
		mvc.perform(post("/push/subscriptions").with(xsrf())
			.cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content(body.replace("fcm.googleapis.com", "10.0.0.5:8443"))).andExpect(status().isBadRequest());
		mvc.perform(post("/push/subscriptions").with(xsrf())
			.cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content(body))
			.andExpect(jsonPath("$.devices").value(1))
			.andExpect(jsonPath("$.publicKey").isNotEmpty());
		mvc.perform(delete("/push/subscriptions").param("endpoint", endpoint).with(xsrf())
			.cookie(otherAgent.accessCookie()));
		mvc.perform(get("/push").cookie(agent.accessCookie())).andExpect(jsonPath("$.devices").value(1));
		mvc.perform(get("/push").cookie(otherAgent.accessCookie())).andExpect(jsonPath("$.devices").value(0));
		mvc.perform(delete("/push/subscriptions").param("endpoint", endpoint).with(xsrf())
			.cookie(agent.accessCookie())).andExpect(jsonPath("$.devices").value(0));
	}

	@Test
	void aDeviceBelongsToWhoeverSubscribedLastEvenInAnotherOffice() throws Exception {
		String endpoint = "https://updates.push.services.mozilla.com/wpush/v2/" + UUID.randomUUID();
		String body = "{\"endpoint\":\"" + endpoint + "\",\"p256dh\":\"" + "B".repeat(87) + "\",\"auth\":\"YWJjZGVmZ2hpamtsbW5vcA\"}";
		var outsider = fixtures.user(fixtures.office("Başka Ofis"), Role.AGENT);
		for (TestUser user : new TestUser[] { agent, otherAgent, outsider }) {
			mvc.perform(post("/push/subscriptions").with(xsrf())
				.cookie(user.accessCookie())
				.contentType(MediaType.APPLICATION_JSON)
				.content(body)).andExpect(jsonPath("$.devices").value(1));
		}
		mvc.perform(get("/push").cookie(agent.accessCookie())).andExpect(jsonPath("$.devices").value(0));
		mvc.perform(get("/push").cookie(otherAgent.accessCookie())).andExpect(jsonPath("$.devices").value(0));
		mvc.perform(get("/push").cookie(outsider.accessCookie())).andExpect(jsonPath("$.devices").value(1));
		// and another office sees nothing of this office's morning
		mvc.perform(get("/briefing").cookie(outsider.accessCookie()))
			.andExpect(jsonPath("$.cooling").isEmpty())
			.andExpect(jsonPath("$.coolingTotal").value(0));
	}

	private String customer(TestUser user, String name, String temperature) throws Exception {
		return JsonPath.read(mvc.perform(post("/customers").with(xsrf())
			.cookie(user.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"fullName\":\"" + name + "\",\"temperature\":\"" + temperature + "\",\"score\":70}"))
			.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
	}

	private void contactedDaysAgo(String customerId, int days) throws Exception {
		mvc.perform(post("/customers/" + customerId + "/interactions").with(xsrf())
			.cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"source\":\"CALL\",\"body\":\"Arandı\",\"occurredAt\":\""
					+ Instant.now().minus(days, ChronoUnit.DAYS).minus(1, ChronoUnit.HOURS) + "\"}"))
			.andExpect(status().isCreated());
	}

}
