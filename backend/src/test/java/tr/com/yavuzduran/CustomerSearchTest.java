package tr.com.yavuzduran;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static tr.com.yavuzduran.support.Fixtures.xsrf;

import java.util.UUID;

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

/** Customer list filters, tags, duplicate phone warning and the interaction history (#3). */
@IntegrationTest
class CustomerSearchTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	Fixtures fixtures;

	TestUser admin;

	TestUser agent;

	TestUser otherAgent;

	@BeforeEach
	void setUp() throws Exception {
		UUID office = fixtures.office("Arama");
		admin = fixtures.user(office, Role.TENANT_ADMIN);
		agent = fixtures.user(office, Role.AGENT);
		otherAgent = fixtures.user(office, Role.AGENT);
		create(agent, "Mehmet Öztürk", "0532 111 22 33", "HOT", 85, "[\"Deniz Konutları\", \"deniz  konutları\"]");
		create(agent, "Ayşe Kaya", "0533 444 55 66", "COLD", 20, "[\"Park Evleri\"]");
		create(otherAgent, "Mehmet Demir", "0544 777 88 99", "WARM", 60, "[\"Deniz Konutları\"]");
	}

	@Test
	void agentSearchesOnlyOwnCustomersByFuzzyNameOrPhone() throws Exception {
		mvc.perform(get("/customers").param("q", "mehmet").cookie(agent.accessCookie()))
			.andExpect(jsonPath("$.total").value(1))
			.andExpect(jsonPath("$.items[0].fullName").value("Mehmet Öztürk"));
		mvc.perform(get("/customers").param("q", "Ozturk").cookie(agent.accessCookie()))
			.andExpect(jsonPath("$.items[0].fullName").value("Mehmet Öztürk"));
		mvc.perform(get("/customers").param("q", "0533 444").cookie(agent.accessCookie()))
			.andExpect(jsonPath("$.total").value(1))
			.andExpect(jsonPath("$.items[0].fullName").value("Ayşe Kaya"));
		mvc.perform(get("/customers").param("q", "mehmet").cookie(admin.accessCookie()))
			.andExpect(jsonPath("$.total").value(2));
	}

	@Test
	void filtersByTemperatureScoreAndTag() throws Exception {
		mvc.perform(get("/customers").param("temperature", "HOT", "WARM").cookie(admin.accessCookie()))
			.andExpect(jsonPath("$.total").value(2));
		mvc.perform(get("/customers").param("minScore", "50").param("maxScore", "70").cookie(admin.accessCookie()))
			.andExpect(jsonPath("$.items[*].fullName", Matchers.contains("Mehmet Demir")));
		mvc.perform(get("/customers").param("tag", "Deniz Konutları").cookie(admin.accessCookie()))
			.andExpect(jsonPath("$.total").value(2));
		mvc.perform(get("/customers").param("owner", otherAgent.id().toString()).cookie(admin.accessCookie()))
			.andExpect(jsonPath("$.total").value(1));
		// an agent cannot widen the scope with owner=
		mvc.perform(get("/customers").param("owner", otherAgent.id().toString()).cookie(agent.accessCookie()))
			.andExpect(jsonPath("$.items[*].fullName", Matchers.not(Matchers.hasItem("Mehmet Demir"))));
		mvc.perform(get("/customers").param("minScore", "101").cookie(admin.accessCookie()))
			.andExpect(status().isBadRequest());
	}

	@Test
	void tagsAreDeduplicatedAndScopedToTheCaller() throws Exception {
		mvc.perform(get("/customers/tags").cookie(agent.accessCookie()))
			.andExpect(jsonPath("$", Matchers.contains("Deniz Konutları", "Park Evleri")));
		mvc.perform(get("/customers/tags").cookie(otherAgent.accessCookie()))
			.andExpect(jsonPath("$", Matchers.contains("Deniz Konutları")));
	}

	@Test
	void duplicatePhoneInTheOfficeNeedsConfirmation() throws Exception {
		String body = customerJson("Mehmet Ö.", "+90 532 111 2233", "WARM", 50, "[]");
		mvc.perform(post("/customers").with(xsrf())
			.cookie(otherAgent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content(body)).andExpect(status().isConflict());
		// the other agent learns who is responsible, not the customer's details
		mvc.perform(get("/customers/phone-check").param("phone", "05321112233").cookie(otherAgent.accessCookie()))
			.andExpect(jsonPath("$.exists").value(true))
			.andExpect(jsonPath("$.customerName").doesNotExist())
			.andExpect(jsonPath("$.ownerName").value("Test AGENT"));
		mvc.perform(get("/customers/phone-check").param("phone", "05321112233").cookie(agent.accessCookie()))
			.andExpect(jsonPath("$.customerName").value("Mehmet Öztürk"));
		mvc.perform(post("/customers").param("allowDuplicatePhone", "true")
			.with(xsrf())
			.cookie(otherAgent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content(body)).andExpect(status().isCreated());
	}

	@Test
	void interactionHistoryFollowsCustomerVisibility() throws Exception {
		String customerId = create(agent, "Zeynep Ak", null, "WARM", 50, "[]");
		String note = mvc.perform(post("/customers/" + customerId + "/interactions").with(xsrf())
			.cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"source\":\"CALL\",\"body\":\"Aradım, hafta sonu bakmaya gelecek.\"}"))
			.andExpect(status().isCreated())
			.andReturn()
			.getResponse()
			.getContentAsString();
		String noteId = JsonPath.read(note, "$.id");

		mvc.perform(get("/customers/" + customerId).cookie(agent.accessCookie()))
			.andExpect(jsonPath("$.lastContactAt").isNotEmpty());
		mvc.perform(get("/customers/" + customerId + "/interactions").cookie(admin.accessCookie()))
			.andExpect(jsonPath("$[0].body").value("Aradım, hafta sonu bakmaya gelecek."));
		mvc.perform(get("/customers/" + customerId + "/interactions").cookie(otherAgent.accessCookie()))
			.andExpect(status().isNotFound());
		mvc.perform(put("/customers/" + customerId + "/interactions/" + noteId).with(xsrf())
			.cookie(otherAgent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"body\":\"x\"}")).andExpect(status().isNotFound());
		mvc.perform(put("/customers/" + customerId + "/interactions/" + noteId).with(xsrf())
			.cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"body\":\"Aradım, cumartesi 11:00'de gelecek.\"}"))
			.andExpect(jsonPath("$.body").value("Aradım, cumartesi 11:00'de gelecek."));
		mvc.perform(post("/customers/" + customerId + "/interactions").with(xsrf())
			.cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"source\":\"VOICE\",\"body\":\"sahte transkript\"}")).andExpect(status().isBadRequest());

		var outsider = fixtures.user(fixtures.office("Dışarı"), Role.TENANT_ADMIN);
		mvc.perform(get("/customers/" + customerId + "/interactions").cookie(outsider.accessCookie()))
			.andExpect(status().isNotFound());
		mvc.perform(post("/customers/" + customerId + "/interactions").with(xsrf())
			.cookie(outsider.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"source\":\"TEXT\",\"body\":\"x\"}")).andExpect(status().isNotFound());
	}

	@Test
	void descriptionIsEditableByTheOwner() throws Exception {
		String customerId = create(agent, "Ali Veli", null, "WARM", 50, "[]");
		mvc.perform(put("/customers/" + customerId + "/description").with(xsrf())
			.cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"description\":\"3+1, okula yakın, krediyle alacak.\"}"))
			.andExpect(jsonPath("$.description").value("3+1, okula yakın, krediyle alacak."));
		mvc.perform(put("/customers/" + customerId + "/description").with(xsrf())
			.cookie(otherAgent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"description\":\"\"}")).andExpect(status().isNotFound());
	}

	private String create(TestUser user, String name, String phone, String temperature, int score, String tags)
			throws Exception {
		String json = mvc.perform(post("/customers").with(xsrf())
			.cookie(user.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content(customerJson(name, phone, temperature, score, tags)))
			.andExpect(status().isCreated())
			.andReturn()
			.getResponse()
			.getContentAsString();
		return JsonPath.read(json, "$.id");
	}

	private static String customerJson(String name, String phone, String temperature, int score, String tags) {
		return "{\"fullName\":\"" + name + "\",\"temperature\":\"" + temperature + "\",\"score\":" + score
				+ ",\"tags\":" + tags + (phone == null ? "" : ",\"phone\":\"" + phone + "\"") + "}";
	}


	@Test
	void anotherOfficeFindsNothing() throws Exception {
		String customerId = create(agent, "Gizli Müşteri", "0555 000 11 22", "HOT", 90, "[\"Deniz Konutları\"]");
		var outsider = fixtures.user(fixtures.office("Rakip"), Role.TENANT_ADMIN);
		for (var param : new String[][] { { "q", "mehmet" }, { "q", "0532 111" }, { "tag", "Deniz Konutları" },
				{ "owner", agent.id().toString() } }) {
			mvc.perform(get("/customers").param(param[0], param[1]).cookie(outsider.accessCookie()))
				.andExpect(jsonPath("$.total").value(0));
		}
		mvc.perform(get("/customers/tags").cookie(outsider.accessCookie())).andExpect(jsonPath("$").isEmpty());
		mvc.perform(get("/customers/phone-check").param("phone", "05550001122").cookie(outsider.accessCookie()))
			.andExpect(jsonPath("$.exists").value(false))
			.andExpect(jsonPath("$.ownerName").doesNotExist());
		mvc.perform(post("/customers").with(xsrf())
			.cookie(outsider.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content(customerJson("Başka Biri", "0555 000 11 22", "WARM", 50, "[]")))
			.andExpect(status().isCreated());
		mvc.perform(put("/customers/" + customerId + "/description").with(xsrf())
			.cookie(outsider.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"description\":\"silindi\"}")).andExpect(status().isNotFound());
		mvc.perform(get("/customers/" + customerId).cookie(agent.accessCookie()))
			.andExpect(jsonPath("$.description").value(""));
	}

	@Test
	void interactionCorrectionsAreScopedToTheirCustomerAndAdminMayCorrect() throws Exception {
		String first = create(agent, "Birinci", null, "WARM", 50, "[]");
		String second = create(agent, "İkinci", null, "WARM", 50, "[]");
		String noteId = JsonPath.read(mvc.perform(post("/customers/" + first + "/interactions").with(xsrf())
			.cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"source\":\"TEXT\",\"body\":\"ilk not\"}"))
			.andReturn()
			.getResponse()
			.getContentAsString(), "$.id");
		// an id from another customer in the path
		mvc.perform(put("/customers/" + second + "/interactions/" + noteId).with(xsrf())
			.cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"body\":\"x\"}")).andExpect(status().isNotFound());
		var outsider = fixtures.user(fixtures.office("Rakip2"), Role.TENANT_ADMIN);
		mvc.perform(put("/customers/" + first + "/interactions/" + noteId).with(xsrf())
			.cookie(outsider.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"body\":\"x\"}")).andExpect(status().isNotFound());
		mvc.perform(put("/customers/" + first + "/interactions/" + noteId).with(xsrf())
			.cookie(admin.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"body\":\"yönetici düzeltti\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.body").value("yönetici düzeltti"));
	}

	@Test
	void platformOperatorOnlySeesTheTenantOfItsToken() throws Exception {
		var operator = fixtures.user(fixtures.office("Platform"), Role.SUPER_ADMIN);
		mvc.perform(get("/customers").param("q", "mehmet").cookie(operator.accessCookie()))
			.andExpect(jsonPath("$.total").value(0));
		mvc.perform(get("/customers/tags").cookie(operator.accessCookie())).andExpect(jsonPath("$").isEmpty());
	}

}
