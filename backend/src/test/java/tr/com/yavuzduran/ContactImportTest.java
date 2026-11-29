package tr.com.yavuzduran;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static tr.com.yavuzduran.support.Fixtures.xsrf;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import tr.com.yavuzduran.support.Fixtures;
import tr.com.yavuzduran.support.Fixtures.TestUser;
import tr.com.yavuzduran.support.IntegrationTest;
import tr.com.yavuzduran.user.Role;

/** Contact import and merging duplicate customers (#12). */
@IntegrationTest
class ContactImportTest {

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
		UUID office = fixtures.office("Rehber");
		admin = fixtures.user(office, Role.TENANT_ADMIN);
		agent = fixtures.user(office, Role.AGENT);
		otherAgent = fixtures.user(office, Role.AGENT);
		outsider = fixtures.user(fixtures.office("Başka"), Role.TENANT_ADMIN);
	}

	@Test
	void previewNormalisesAndFindsConflictsWithoutRevealingOtherAgentsCustomers() throws Exception {
		String mine = customer(agent, "Benim Müşterim", "0532 111 22 33", "[]");
		customer(otherAgent, "Gizli Müşteri", "0533 444 55 66", "[]");
		String csv = "Ad Soyad;Telefon;E-posta\n" + "Yeni Kişi;0544 000 11 22;yeni@example.com\n"
				+ "Benim;+90 532 111 2233;\n" + "Onun;05334445566;\n" + "Tekrar;0544-000-11-22;\n"
				+ "Bozuk;12;\n";
		mvc.perform(multipart("/imports/contacts/preview-file")
			.file(new MockMultipartFile("file", "liste.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8)))
			.with(xsrf())
			.cookie(agent.accessCookie()))
			.andExpect(jsonPath("$[*].status", contains("NEW", "EXISTS", "EXISTS", "DUPLICATE", "INVALID")))
			.andExpect(jsonPath("$[0].phone").value("+905440001122"))
			.andExpect(jsonPath("$[1].existingCustomerId").value(mine))
			.andExpect(jsonPath("$[2].existingCustomerId").doesNotExist())
			.andExpect(jsonPath("$[2].existingName").doesNotExist())
			.andExpect(jsonPath("$[2].existingOwnerName").value("Test AGENT"));
		// another office sees its own world: the number is new there
		mvc.perform(post("/imports/contacts/preview").with(xsrf())
			.cookie(outsider.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"contacts\":[{\"name\":\"X\",\"phone\":\"05321112233\"}]}"))
			.andExpect(jsonPath("$[0].status").value("NEW"));
	}

	@Test
	void importCreatesTaggedLeadsAndMergesOnlyIntoVisibleCustomers() throws Exception {
		String mine = customer(agent, "Mevcut", "0532 111 22 33", "[\"eski\"]");
		String others = customer(otherAgent, "Başkasının", "0533 444 55 66", "[]");
		String body = "{\"tags\":[\"Fuar 2026\"],\"source\":\"Rehber\",\"rows\":["
				+ "{\"name\":\"Yeni Kişi\",\"phone\":\"0544 000 11 22\",\"email\":\"yeni@example.com\",\"action\":\"CREATE\"},"
				+ "{\"name\":\"Mevcut\",\"phone\":\"05321112233\",\"email\":\"mevcut@example.com\",\"action\":\"MERGE\","
				+ "\"mergeIntoCustomerId\":\"" + mine + "\"},"
				+ "{\"name\":\"Sızma\",\"phone\":\"05334445566\",\"action\":\"MERGE\",\"mergeIntoCustomerId\":\"" + others + "\"},"
				+ "{\"name\":\"Kopya\",\"phone\":\"05334445566\",\"action\":\"CREATE\"},"
				+ "{\"name\":\"Atla\",\"phone\":\"05550000000\",\"action\":\"SKIP\"}]}";
		mvc.perform(post("/imports/contacts").with(xsrf())
			.cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content(body))
			.andExpect(jsonPath("$.created").value(1))
			.andExpect(jsonPath("$.merged").value(1))
			.andExpect(jsonPath("$.skipped").value(3))
			.andExpect(jsonPath("$.problems", hasSize(2)));
		mvc.perform(get("/customers").param("tag", "Fuar 2026").cookie(agent.accessCookie()))
			.andExpect(jsonPath("$.items[*].fullName", org.hamcrest.Matchers.containsInAnyOrder("Yeni Kişi", "Mevcut")));
		mvc.perform(get("/customers").param("q", "Yeni Kişi").cookie(agent.accessCookie()))
			.andExpect(jsonPath("$.items[0].source").value("Rehber"))
			.andExpect(jsonPath("$.items[0].temperature").value("COLD"));
		mvc.perform(get("/customers/" + mine).cookie(agent.accessCookie()))
			.andExpect(jsonPath("$.tags", contains("eski", "Fuar 2026")))
			.andExpect(jsonPath("$.email").value("mevcut@example.com"));
		mvc.perform(get("/customers/" + others).cookie(otherAgent.accessCookie()))
			.andExpect(jsonPath("$.tags", hasSize(0)));
	}

	@Test
	void duplicatesAreMergedWithTheirHistoryTasksAndInquiries() throws Exception {
		String keep = customer(agent, "Ali Veli", "0532 999 88 77", "[\"a\"]");
		String dup = customer(admin, "Ali V.", null, "[\"b\"]");
		mvc.perform(post("/customers/" + dup + "/interactions").with(xsrf())
			.cookie(admin.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"source\":\"CALL\",\"body\":\"Kopyadaki görüşme\"}")).andExpect(status().isCreated());
		mvc.perform(post("/tasks").with(xsrf())
			.cookie(admin.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"customerId\":\"" + dup + "\",\"title\":\"Ara\",\"dueAt\":\"" + Instant.now().plusSeconds(3600)
					+ "\"}")).andExpect(status().isCreated());
		String inquiry = JsonPath.read(mvc.perform(post("/inquiries").with(xsrf())
			.cookie(admin.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"customerId\":\"" + dup + "\",\"dealType\":\"SALE\",\"propertyType\":\"APARTMENT\","
					+ "\"status\":\"OPEN\",\"mortgage\":false,\"tradeIn\":false}"))
			.andReturn().getResponse().getContentAsString(), "$.id");

		// an agent cannot merge someone else's customer
		mvc.perform(post("/customers/" + keep + "/merge").with(xsrf())
			.cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"duplicateId\":\"" + dup + "\"}")).andExpect(status().isNotFound());
		mvc.perform(post("/customers/" + keep + "/merge").with(xsrf())
			.cookie(outsider.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"duplicateId\":\"" + dup + "\"}")).andExpect(status().isNotFound());

		mvc.perform(post("/customers/" + keep + "/merge").with(xsrf())
			.cookie(admin.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"duplicateId\":\"" + dup + "\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.tags", contains("a", "b")));
		mvc.perform(get("/customers/" + dup).cookie(admin.accessCookie())).andExpect(status().isNotFound());
		mvc.perform(get("/customers/" + keep + "/interactions").cookie(agent.accessCookie()))
			.andExpect(jsonPath("$[*].body", contains("Kopyadaki görüşme")));
		mvc.perform(get("/customers/" + keep + "/tasks").cookie(admin.accessCookie()))
			.andExpect(jsonPath("$", hasSize(1)));
		// the inquiry follows the kept customer and its agent
		mvc.perform(get("/inquiries/" + inquiry).cookie(agent.accessCookie()))
			.andExpect(jsonPath("$.customerId").value(keep));
	}

	@Test
	void mergeAcrossAgentsMovesOpenTasksAndFillsEmptyFields() throws Exception {
		String keep = customer(agent, "Ayşe Kaya", "0532 444 33 22", "[]");
		String dup = JsonPath.read(mvc.perform(post("/customers").with(xsrf())
			.cookie(otherAgent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"fullName\":\"Ayşe K.\",\"temperature\":\"HOT\",\"score\":80,\"budgetMin\":3000000,"
					+ "\"budgetMax\":4000000,\"budgetNote\":\"Kredi onaylı\",\"description\":\"Bahçe istiyor\"}"))
			.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
		mvc.perform(post("/tasks").with(xsrf())
			.cookie(otherAgent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"customerId\":\"" + dup + "\",\"title\":\"Geri ara\",\"dueAt\":\""
					+ Instant.now().plusSeconds(3600) + "\"}")).andExpect(status().isCreated());

		mvc.perform(post("/customers/" + keep + "/merge").with(xsrf())
			.cookie(admin.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"duplicateId\":\"" + dup + "\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.budgetMin").value(3000000))
			.andExpect(jsonPath("$.budgetNote").value("Kredi onaylı"))
			.andExpect(jsonPath("$.score").value(80))
			.andExpect(jsonPath("$.description").value(org.hamcrest.Matchers.containsString("Ayşe K.")))
			.andExpect(jsonPath("$.description").value(org.hamcrest.Matchers.containsString("Bahçe istiyor")));
		// the open task went to the kept customer's agent; the previous agent keeps nothing about them
		mvc.perform(get("/customers/" + keep + "/tasks").cookie(agent.accessCookie()))
			.andExpect(jsonPath("$[*].title", contains("Geri ara")));
		mvc.perform(get("/tasks/agenda").cookie(otherAgent.accessCookie()))
			.andExpect(jsonPath("$..title", org.hamcrest.Matchers.not(org.hamcrest.Matchers.hasItem("Geri ara"))));
	}

	@Test
	void agentMergesOwnCustomersOnly() throws Exception {
		String a = customer(agent, "Mert", "0532 123 00 11", "[]");
		String b = customer(agent, "Mert Y.", null, "[]");
		String foreign = customer(otherAgent, "Mert Başka", null, "[]");
		mvc.perform(post("/customers/" + a + "/merge").with(xsrf())
			.cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"duplicateId\":\"" + foreign + "\"}")).andExpect(status().isNotFound());
		mvc.perform(post("/customers/" + a + "/merge").with(xsrf())
			.cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"duplicateId\":\"" + b + "\"}")).andExpect(status().isOk());
		mvc.perform(get("/customers/" + foreign).cookie(otherAgent.accessCookie())).andExpect(status().isOk());
	}

	@Test
	void phoneCheckPrefersTheCallersOwnCustomer() throws Exception {
		mvc.perform(post("/customers").with(xsrf())
			.cookie(otherAgent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"fullName\":\"Önce\",\"phone\":\"05329990011\",\"temperature\":\"WARM\",\"score\":50}"))
			.andExpect(status().isCreated());
		String mine = JsonPath.read(mvc.perform(post("/customers").param("allowDuplicatePhone", "true").with(xsrf())
			.cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"fullName\":\"Benim\",\"phone\":\"05329990011\",\"temperature\":\"WARM\",\"score\":50}"))
			.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
		mvc.perform(get("/customers/phone-check").param("phone", "0532 999 00 11").cookie(agent.accessCookie()))
			.andExpect(jsonPath("$.customerId").value(mine));
	}

	@Test
	void duplicatesListOnlyShowsWhatTheCallerSees() throws Exception {
		customer(agent, "Bir", "0532 777 66 55", "[]");
		customer(agent, "İki", null, "[]");
		mvc.perform(post("/customers").param("allowDuplicatePhone", "true").with(xsrf())
			.cookie(otherAgent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"fullName\":\"Üç\",\"phone\":\"05327776655\",\"temperature\":\"WARM\",\"score\":50}"))
			.andExpect(status().isCreated());
		mvc.perform(get("/customers/duplicates").cookie(admin.accessCookie()))
			.andExpect(jsonPath("$", hasSize(1)))
			.andExpect(jsonPath("$[0]", hasSize(2)));
		mvc.perform(get("/customers/duplicates").cookie(agent.accessCookie())).andExpect(jsonPath("$", hasSize(0)));
		mvc.perform(get("/customers/duplicates").cookie(outsider.accessCookie())).andExpect(jsonPath("$", hasSize(0)));
	}

	private String customer(TestUser user, String name, String phone, String tags) throws Exception {
		return JsonPath.read(mvc.perform(post("/customers").with(xsrf())
			.cookie(user.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"fullName\":\"" + name + "\"" + (phone == null ? "" : ",\"phone\":\"" + phone + "\"")
					+ ",\"temperature\":\"WARM\",\"score\":50,\"tags\":" + tags + "}"))
			.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
	}

}
