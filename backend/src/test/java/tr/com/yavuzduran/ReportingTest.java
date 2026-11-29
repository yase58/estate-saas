package tr.com.yavuzduran;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static tr.com.yavuzduran.support.Fixtures.xsrf;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import tr.com.yavuzduran.support.Fixtures;
import tr.com.yavuzduran.support.Fixtures.TestUser;
import tr.com.yavuzduran.support.IntegrationTest;
import tr.com.yavuzduran.tenant.TenantContext;
import tr.com.yavuzduran.user.Role;

/** Reports, exports and the audit log (#19). */
@IntegrationTest
class ReportingTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	Fixtures fixtures;

	@Autowired
	JdbcTemplate jdbc;

	TestUser admin;

	TestUser agent;

	TestUser otherAgent;

	TestUser outsider;

	@BeforeEach
	void setUp() throws Exception {
		UUID office = fixtures.office("Rapor");
		admin = fixtures.user(office, Role.TENANT_ADMIN);
		agent = fixtures.user(office, Role.AGENT);
		otherAgent = fixtures.user(office, Role.AGENT);
		outsider = fixtures.user(fixtures.office("Dış"), Role.TENANT_ADMIN);
		mvc.perform(post("/projects").with(xsrf())
			.cookie(admin.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"name\":\"Mavi Konutlar\",\"category\":\"RESIDENTIAL\",\"roomTypes\":[]}"))
			.andExpect(status().isCreated());
		customer(agent, "Ayla Sıcak", "HOT", 3_000_000, "[\"mavi konutlar\"]");
		customer(agent, "=HYPERLINK(\\\"http://x\\\")", "WARM", null, "[]");
		customer(otherAgent, "Başkasının Müşterisi", "HOT", 25_000_000, "[\"Mavi Konutlar\"]");
	}

	@Test
	void reportsCountWhatTheCallerSees() throws Exception {
		mvc.perform(get("/analytics").cookie(admin.accessCookie()))
			.andExpect(jsonPath("$.temperatures[0].key").value("HOT"))
			.andExpect(jsonPath("$.temperatures[0].count").value(2))
			.andExpect(jsonPath("$.projects[0].key").value("Mavi Konutlar"))
			.andExpect(jsonPath("$.projects[0].count").value(2))
			.andExpect(jsonPath("$.budgets[?(@.key == '20M+')].count", hasItem(1)))
			.andExpect(jsonPath("$.agents.length()").value(3));
		mvc.perform(get("/analytics").cookie(agent.accessCookie()))
			.andExpect(jsonPath("$.temperatures[0].count").value(1))
			.andExpect(jsonPath("$.projects[0].count").value(1))
			.andExpect(jsonPath("$.budgets[?(@.key == '20M+')].count", hasItem(0)))
			.andExpect(jsonPath("$.agents.length()").value(1))
			.andExpect(jsonPath("$.agents[0].customers").value(2));
		// an agent cannot widen the view with agentUserId
		mvc.perform(get("/analytics").param("agentUserId", otherAgent.id().toString()).cookie(agent.accessCookie()))
			.andExpect(jsonPath("$.agents[0].userId").value(agent.id().toString()));
		mvc.perform(get("/analytics").cookie(outsider.accessCookie()))
			.andExpect(jsonPath("$.temperatures[0].count").value(0))
			.andExpect(jsonPath("$.projects").isEmpty());
	}

	@Test
	void exportsHoldOnlyVisibleRowsAreSafeInExcelAndAudited() throws Exception {
		String csv = new String(mvc.perform(get("/exports/customers").param("format", "CSV").cookie(agent.accessCookie()))
			.andExpect(status().isOk())
			.andReturn().getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
		assertThat(csv).contains("Ayla Sıcak").doesNotContain("Başkasının Müşterisi");
		// a cell starting with = must not become a formula
		assertThat(csv).contains("\"'=HYPERLINK(\"\"http://x\"\")\"").doesNotContain(";=HYPERLINK").doesNotContain("\n=HYPERLINK");
		byte[] xlsx = mvc.perform(get("/exports/listings").cookie(admin.accessCookie()))
			.andExpect(status().isOk())
			.andReturn().getResponse().getContentAsByteArray();
		assertThat(new String(xlsx, 0, 2, StandardCharsets.US_ASCII)).isEqualTo("PK");

		mvc.perform(get("/audit").cookie(admin.accessCookie()))
			.andExpect(jsonPath("$[*].action", hasItem("EXPORT")))
			.andExpect(jsonPath("$[?(@.action == 'EXPORT')].detail", hasItem("Müşteriler: 2 satır")));
		mvc.perform(get("/audit").cookie(agent.accessCookie())).andExpect(status().isNotFound());
		mvc.perform(get("/audit").cookie(outsider.accessCookie())).andExpect(jsonPath("$").isEmpty());
	}

	@Test
	void theAuditLogIsAppendOnlyAndShowsThePlatformOperator() throws Exception {
		String doomed = customer(agent, "Silinecek", "COLD", null, "[]");
		mvc.perform(delete("/customers/" + doomed).with(xsrf()).cookie(agent.accessCookie()))
			.andExpect(status().is2xxSuccessful());
		var operator = fixtures.user(fixtures.office("Platform"), Role.SUPER_ADMIN);
		mvc.perform(post("/platform/offices/" + agent.tenantId() + "/users/" + agent.id() + "/password").with(xsrf())
			.cookie(operator.accessCookie())).andExpect(status().isOk());
		mvc.perform(get("/audit").cookie(admin.accessCookie()))
			.andExpect(jsonPath("$[?(@.action == 'CUSTOMER_DELETED')].detail", hasItem("Silinecek")))
			.andExpect(jsonPath("$[?(@.action == 'PASSWORD_RESET')].actorLabel", hasItem("Platform yöneticisi")));
		assertThatThrownBy(() -> TenantContext.call(agent.tenantId(),
				() -> jdbc.update("update audit_events set detail = 'x'")))
			.isInstanceOf(org.springframework.dao.DataAccessException.class);
		assertThatThrownBy(() -> TenantContext.call(agent.tenantId(), () -> jdbc.update("delete from audit_events")))
			.isInstanceOf(org.springframework.dao.DataAccessException.class);
	}

	@Test
	void exportsStayInTheOfficeAndStartOnlyFromTheApp() throws Exception {
		String customerId = JsonPath.read(mvc.perform(get("/customers").cookie(otherAgent.accessCookie()))
			.andReturn().getResponse().getContentAsString(), "$.items[0].id");
		mvc.perform(post("/inquiries").with(xsrf())
			.cookie(otherAgent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"customerId\":\"" + customerId + "\",\"dealType\":\"SALE\",\"propertyType\":\"VILLA\","
					+ "\"status\":\"OPEN\",\"mortgage\":false,\"tradeIn\":false}"))
			.andExpect(status().isCreated());
		for (String path : new String[] { "/exports/customers", "/exports/inquiries", "/exports/listings" }) {
			String csv = new String(mvc.perform(get(path).param("format", "CSV").cookie(outsider.accessCookie()))
				.andReturn().getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
			assertThat(csv).doesNotContain("Ayla Sıcak").doesNotContain("Başkasının Müşterisi");
		}
		String own = new String(mvc.perform(get("/exports/inquiries").param("format", "CSV").cookie(agent.accessCookie()))
			.andReturn().getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
		assertThat(own).doesNotContain("Başkasının Müşterisi");
		String theirs = new String(mvc.perform(get("/exports/inquiries").param("format", "CSV")
			.cookie(otherAgent.accessCookie())).andReturn().getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
		assertThat(theirs).contains("Başkasının Müşterisi");
		// a link on another site cannot start an export in the user's name
		mvc.perform(get("/exports/customers").header("Sec-Fetch-Site", "cross-site").cookie(agent.accessCookie()))
			.andExpect(status().isForbidden());
		mvc.perform(get("/exports/customers").header("Sec-Fetch-Site", "same-origin").cookie(agent.accessCookie()))
			.andExpect(status().isOk());
		// an admin naming another office's user gets nothing of theirs
		mvc.perform(get("/analytics").param("agentUserId", agent.id().toString()).cookie(outsider.accessCookie()))
			.andExpect(jsonPath("$.agents").isEmpty())
			.andExpect(jsonPath("$.temperatures[0].count").value(0));
		// and the operator's actions here are not in another office's log
		var operator = fixtures.user(fixtures.office("Platform2"), Role.SUPER_ADMIN);
		mvc.perform(post("/platform/offices/" + agent.tenantId() + "/users/" + agent.id() + "/password").with(xsrf())
			.cookie(operator.accessCookie())).andExpect(status().isOk());
		mvc.perform(get("/audit").cookie(outsider.accessCookie()))
			.andExpect(jsonPath("$[*].action", not(hasItem("PASSWORD_RESET"))));
	}

	private String customer(TestUser user, String name, String temperature, Integer budgetMax, String tags)
			throws Exception {
		return JsonPath.read(mvc.perform(post("/customers").with(xsrf())
			.cookie(user.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"fullName\":\"" + name + "\",\"temperature\":\"" + temperature + "\",\"score\":50,\"tags\":"
					+ tags + (budgetMax == null ? "" : ",\"budgetMax\":" + budgetMax) + "}"))
			.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
	}

}
