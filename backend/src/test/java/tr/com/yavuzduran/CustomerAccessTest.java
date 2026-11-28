package tr.com.yavuzduran;

import static tr.com.yavuzduran.support.Fixtures.xsrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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

/** Tenant isolation and agent-level visibility on the customer API (ADR-0003, ADR-0006). */
@IntegrationTest
class CustomerAccessTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	Fixtures fixtures;

	TestUser adminA;

	TestUser agentA1;

	TestUser agentA2;

	TestUser adminB;

	String customerId;

	@BeforeEach
	void setUp() throws Exception {
		UUID officeA = fixtures.office("Ofis A");
		UUID officeB = fixtures.office("Ofis B");
		adminA = fixtures.user(officeA, Role.TENANT_ADMIN);
		agentA1 = fixtures.user(officeA, Role.AGENT);
		agentA2 = fixtures.user(officeA, Role.AGENT);
		adminB = fixtures.user(officeB, Role.TENANT_ADMIN);
		customerId = create(agentA1, body("Ayşe Yılmaz", "0532 123 45 67", null));
	}

	@Test
	void ownerAgentAndOfficeAdminSeeTheCustomer() throws Exception {
		mvc.perform(get("/customers/" + customerId).cookie(agentA1.accessCookie()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.phone").value("+905321234567"))
			.andExpect(jsonPath("$.ownerUserId").value(agentA1.id().toString()));
		mvc.perform(get("/customers/" + customerId).cookie(adminA.accessCookie())).andExpect(status().isOk());
		mvc.perform(get("/customers").cookie(adminA.accessCookie()))
			.andExpect(jsonPath("$.items[?(@.id == '" + customerId + "')]").isNotEmpty());
	}

	@Test
	void otherAgentOfTheSameOfficeGetsNotFound() throws Exception {
		mvc.perform(get("/customers/" + customerId).cookie(agentA2.accessCookie())).andExpect(status().isNotFound());
		mvc.perform(put("/customers/" + customerId).with(xsrf())
			.cookie(agentA2.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content(body("Değişti", null, null))).andExpect(status().isNotFound());
		mvc.perform(delete("/customers/" + customerId).with(xsrf()).cookie(agentA2.accessCookie()))
			.andExpect(status().isNotFound());
		mvc.perform(get("/customers").cookie(agentA2.accessCookie())).andExpect(jsonPath("$.items").isEmpty());
	}

	@Test
	void otherOfficeGetsNotFoundEvenAsAdmin() throws Exception {
		mvc.perform(get("/customers/" + customerId).cookie(adminB.accessCookie())).andExpect(status().isNotFound());
		mvc.perform(put("/customers/" + customerId).with(xsrf())
			.cookie(adminB.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content(body("Ele geçirildi", null, null))).andExpect(status().isNotFound());
		mvc.perform(delete("/customers/" + customerId).with(xsrf()).cookie(adminB.accessCookie()))
			.andExpect(status().isNotFound());
		mvc.perform(get("/customers").cookie(adminB.accessCookie()))
			.andExpect(jsonPath("$.items[?(@.id == '" + customerId + "')]").isEmpty());
		// still intact for its owner
		mvc.perform(get("/customers/" + customerId).cookie(agentA1.accessCookie()))
			.andExpect(jsonPath("$.fullName").value("Ayşe Yılmaz"));
	}

	@Test
	void onlyTheAdminReassignsAndOnlyWithinTheOffice() throws Exception {
		mvc.perform(put("/customers/" + customerId).with(xsrf())
			.cookie(agentA1.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content(body("Ayşe Yılmaz", null, agentA2.id()))).andExpect(status().isBadRequest());
		mvc.perform(put("/customers/" + customerId).with(xsrf())
			.cookie(adminA.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content(body("Ayşe Yılmaz", null, adminB.id()))).andExpect(status().isBadRequest());

		mvc.perform(put("/customers/" + customerId).with(xsrf())
			.cookie(adminA.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content(body("Ayşe Yılmaz", null, agentA2.id()))).andExpect(status().isOk());
		mvc.perform(get("/customers/" + customerId).cookie(agentA2.accessCookie())).andExpect(status().isOk());
		mvc.perform(get("/customers/" + customerId).cookie(agentA1.accessCookie())).andExpect(status().isNotFound());
	}

	@Test
	void agentCannotCreateACustomerForSomeoneElse() throws Exception {
		mvc.perform(post("/customers").with(xsrf())
			.cookie(agentA1.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content(body("Mehmet", null, agentA2.id()))).andExpect(status().isBadRequest());
	}

	private String create(TestUser user, String body) throws Exception {
		String json = mvc.perform(post("/customers").with(xsrf())
			.cookie(user.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content(body))
			.andExpect(status().isCreated())
			.andReturn()
			.getResponse()
			.getContentAsString();
		return JsonPath.read(json, "$.id");
	}

	private static String body(String name, String phone, UUID owner) {
		return "{\"fullName\":\"" + name + "\",\"temperature\":\"HOT\",\"score\":70,\"budgetMin\":2500000,"
				+ "\"budgetMax\":4000000" + (phone == null ? "" : ",\"phone\":\"" + phone + "\"")
				+ (owner == null ? "" : ",\"ownerUserId\":\"" + owner + "\"") + "}";
	}

}
