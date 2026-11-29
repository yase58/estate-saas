package tr.com.yavuzduran;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static tr.com.yavuzduran.support.Fixtures.xsrf;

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

/** Rule-based inquiry ↔ listing matching (#11). */
@IntegrationTest
class MatchingTest {

	static final int ANKARA = 6;

	static final int CANKAYA = 1231;

	static final int ISTANBUL = 34;

	@Autowired
	MockMvc mvc;

	@Autowired
	Fixtures fixtures;

	TestUser admin;

	TestUser agent;

	TestUser otherAgent;

	TestUser outsider;

	String customer;

	@BeforeEach
	void setUp() throws Exception {
		UUID office = fixtures.office("Eşleşme");
		admin = fixtures.user(office, Role.TENANT_ADMIN);
		agent = fixtures.user(office, Role.AGENT);
		otherAgent = fixtures.user(office, Role.AGENT);
		outsider = fixtures.user(fixtures.office("Diğer"), Role.TENANT_ADMIN);
		customer = JsonPath.read(mvc.perform(post("/customers").with(xsrf())
			.cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"fullName\":\"Zeynep Arayan\",\"phone\":\"05321234567\",\"temperature\":\"HOT\",\"score\":80}"))
			.andReturn().getResponse().getContentAsString(), "$.id");
	}

	@Test
	void scoresAndReasonsFollowTheRules() throws Exception {
		String perfect = listing(otherAgent, "Tam uygun", "SALE", ANKARA, CANKAYA, 8_750_000, 140, "3+1", true);
		String slightlyOver = listing(otherAgent, "Biraz pahalı", "SALE", ANKARA, CANKAYA, 10_400_000, 140, "3+1", true);
		listing(otherAgent, "Çok pahalı", "SALE", ANKARA, CANKAYA, 11_500_000, 140, "3+1", true);
		listing(otherAgent, "Kiralık", "RENT", ANKARA, CANKAYA, 30_000, 140, "3+1", true);
		listing(otherAgent, "İstanbul", "SALE", ISTANBUL, null, 8_000_000, 140, "3+1", true);
		inquiry(agent, "OPEN");

		mvc.perform(get("/matches").cookie(agent.accessCookie()))
			.andExpect(jsonPath("$[*].listingId", contains(perfect, slightlyOver)))
			.andExpect(jsonPath("$[0].score").value(95))
			.andExpect(jsonPath("$[0].reasons", hasItem("Aynı ilçe")))
			.andExpect(jsonPath("$[0].reasons", hasItem("Fiyat bütçe içinde")))
			.andExpect(jsonPath("$[0].suggestedAction").value("CALL"))
			.andExpect(jsonPath("$[0].customerPhone").value("+905321234567"))
			.andExpect(jsonPath("$[0].listingSummary").value("3+1, 140 m², Çankaya / Ankara"))
			.andExpect(jsonPath("$[1].reasons", hasItem("Fiyat bütçenin %9 üstünde")))
			.andExpect(jsonPath("$[1].score").value(85));
	}

	@Test
	void savingAListingOrInquiryRecalculatesAndKeepsTheAgentsFollowUp() throws Exception {
		String inquiry = inquiry(agent, "OPEN");
		String id = listing(otherAgent, "Sonradan gelen", "SALE", ANKARA, CANKAYA, 9_000_000, 150, "3+1", false);
		String match = JsonPath.read(mvc.perform(get("/matches").cookie(agent.accessCookie()))
			.andExpect(jsonPath("$", hasSize(1)))
			.andExpect(jsonPath("$[0].reasons", hasItem("Müşteri kredi kullanacak, ilan krediye uygun değil")))
			.andReturn().getResponse().getContentAsString(), "$[0].id");
		mvc.perform(put("/matches/" + match + "/status").with(xsrf())
			.cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"status\":\"CONTACTED\"}")).andExpect(jsonPath("$.suggestedAction").value("NONE"));
		// price drops: rescored, follow-up kept
		update(otherAgent, id, "Sonradan gelen", 7_500_000, true);
		mvc.perform(get("/matches").cookie(agent.accessCookie()))
			.andExpect(jsonPath("$[0].id").value(match))
			.andExpect(jsonPath("$[0].status").value("CONTACTED"))
			.andExpect(jsonPath("$[0].score").value(95));
		// a price far above the budget ends the match
		update(otherAgent, id, "Sonradan gelen", 12_000_000, true);
		mvc.perform(get("/matches").cookie(agent.accessCookie())).andExpect(jsonPath("$", hasSize(0)));
		update(otherAgent, id, "Sonradan gelen", 9_000_000, true);
		mvc.perform(get("/matches").cookie(agent.accessCookie())).andExpect(jsonPath("$", hasSize(1)));
		// a closed inquiry has no matches
		mvc.perform(put("/inquiries/" + inquiry).with(xsrf())
			.cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content(inquiryBody("CLOSED"))).andExpect(status().isOk());
		mvc.perform(get("/matches").cookie(agent.accessCookie())).andExpect(jsonPath("$", hasSize(0)));
	}

	@Test
	void matchesAreSeenLikeTheInquiryAndCanBeFiltered() throws Exception {
		inquiry(agent, "OPEN");
		listing(otherAgent, "Görünür ilan", "SALE", ANKARA, CANKAYA, 8_000_000, 140, "3+1", true);
		mvc.perform(get("/matches").cookie(otherAgent.accessCookie())).andExpect(jsonPath("$", hasSize(0)));
		mvc.perform(get("/matches").cookie(outsider.accessCookie())).andExpect(jsonPath("$", hasSize(0)));
		mvc.perform(get("/matches").cookie(admin.accessCookie())).andExpect(jsonPath("$", hasSize(1)));
		mvc.perform(get("/matches").param("agent", agent.id().toString()).cookie(admin.accessCookie()))
			.andExpect(jsonPath("$", hasSize(1)));
		mvc.perform(get("/matches").param("agent", otherAgent.id().toString()).cookie(admin.accessCookie()))
			.andExpect(jsonPath("$", hasSize(0)));
		mvc.perform(get("/matches").param("q", "zeynep").cookie(admin.accessCookie()))
			.andExpect(jsonPath("$", hasSize(1)));
		mvc.perform(get("/matches").param("q", "görünür").cookie(agent.accessCookie()))
			.andExpect(jsonPath("$", hasSize(1)));
		mvc.perform(get("/matches").param("q", "yok böyle").cookie(agent.accessCookie()))
			.andExpect(jsonPath("$", hasSize(0)));
		mvc.perform(get("/matches").param("customerId", customer).cookie(agent.accessCookie()))
			.andExpect(jsonPath("$", hasSize(1)));
		String match = JsonPath.read(mvc.perform(get("/matches").cookie(agent.accessCookie()))
			.andReturn().getResponse().getContentAsString(), "$[0].id");
		for (TestUser other : new TestUser[] { otherAgent, outsider }) {
			mvc.perform(put("/matches/" + match + "/status").with(xsrf())
				.cookie(other.accessCookie())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"status\":\"DISMISSED\"}")).andExpect(status().isNotFound());
		}
		mvc.perform(put("/matches/" + match + "/status").with(xsrf())
			.cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"status\":\"DISMISSED\"}")).andExpect(status().isOk());
		mvc.perform(get("/matches").cookie(agent.accessCookie())).andExpect(jsonPath("$", hasSize(0)));
		mvc.perform(get("/matches").param("status", "DISMISSED").cookie(agent.accessCookie()))
			.andExpect(jsonPath("$", hasSize(1)));
	}

	@Test
	void anActedOnMatchKeepsItsStateWhenItDropsOutAndReturns() throws Exception {
		inquiry(agent, "OPEN");
		String id = listing(otherAgent, "Gidip gelen", "SALE", ANKARA, CANKAYA, 9_000_000, 150, "3+1", true);
		String match = JsonPath.read(mvc.perform(get("/matches").cookie(agent.accessCookie()))
			.andReturn().getResponse().getContentAsString(), "$[0].id");
		mvc.perform(put("/matches/" + match + "/status").with(xsrf()).cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"DISMISSED\"}")).andExpect(status().isOk());
		update(otherAgent, id, "Gidip gelen", 12_000_000, true);
		mvc.perform(get("/matches").param("status", "DISMISSED").cookie(agent.accessCookie()))
			.andExpect(jsonPath("$", hasSize(0)));
		update(otherAgent, id, "Gidip gelen", 9_000_000, true);
		mvc.perform(get("/matches").cookie(agent.accessCookie())).andExpect(jsonPath("$", hasSize(0)));
		mvc.perform(get("/matches").param("status", "DISMISSED").cookie(agent.accessCookie()))
			.andExpect(jsonPath("$[*].id", contains(match)));
	}

	@Test
	void otherOfficesNeverTakePartInMatching() throws Exception {
		inquiry(agent, "OPEN");
		listing(outsider, "Rakibin ilanı", "SALE", ANKARA, CANKAYA, 8_000_000, 140, "3+1", true);
		String outsiderCustomer = JsonPath.read(mvc.perform(post("/customers").with(xsrf())
			.cookie(outsider.accessCookie()).contentType(MediaType.APPLICATION_JSON)
			.content("{\"fullName\":\"Rakip Müşteri\",\"temperature\":\"HOT\",\"score\":80}"))
			.andReturn().getResponse().getContentAsString(), "$.id");
		mvc.perform(post("/inquiries").with(xsrf()).cookie(outsider.accessCookie())
			.contentType(MediaType.APPLICATION_JSON).content(inquiryBody("OPEN").replace(customer, outsiderCustomer)))
			.andExpect(status().isCreated());
		listing(otherAgent, "Bizim ilan", "SALE", ANKARA, CANKAYA, 8_000_000, 140, "3+1", true);
		mvc.perform(get("/matches").cookie(admin.accessCookie()))
			.andExpect(jsonPath("$[*].listingTitle", contains("Bizim ilan")));
		mvc.perform(get("/matches").cookie(outsider.accessCookie()))
			.andExpect(jsonPath("$[*].listingTitle", contains("Rakibin ilanı")))
			.andExpect(jsonPath("$[*].customerName", contains("Rakip Müşteri")));
	}

	@Test
	void theListingsAgentCannotLearnAboutOtherAgentsCustomers() throws Exception {
		inquiry(agent, "OPEN");
		String id = listing(otherAgent, "Benim ilanım", "SALE", ANKARA, CANKAYA, 8_000_000, 140, "3+1", true);
		mvc.perform(get("/matches").param("listingId", id).cookie(otherAgent.accessCookie()))
			.andExpect(jsonPath("$", hasSize(0)));
		mvc.perform(get("/matches").param("q", "zeynep").cookie(otherAgent.accessCookie()))
			.andExpect(jsonPath("$", hasSize(0)));
		String match = JsonPath.read(mvc.perform(get("/matches").cookie(admin.accessCookie()))
			.andReturn().getResponse().getContentAsString(), "$[0].id");
		mvc.perform(put("/matches/" + match + "/status").with(xsrf()).cookie(admin.accessCookie())
			.contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"CONTACTED\"}")).andExpect(status().isOk());
		// the customer moves to the listing's agent: the match moves with it
		mvc.perform(put("/customers/" + customer).with(xsrf()).cookie(admin.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"fullName\":\"Zeynep Arayan\",\"phone\":\"05321234567\",\"temperature\":\"HOT\",\"score\":80,"
					+ "\"ownerUserId\":\"" + otherAgent.id() + "\"}")).andExpect(status().isOk());
		mvc.perform(get("/matches").cookie(agent.accessCookie())).andExpect(jsonPath("$", hasSize(0)));
		mvc.perform(put("/matches/" + match + "/status").with(xsrf()).cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"NEW\"}")).andExpect(status().isNotFound());
		mvc.perform(get("/matches").cookie(otherAgent.accessCookie()))
			.andExpect(jsonPath("$[*].id", contains(match)))
			.andExpect(jsonPath("$[0].status").value("CONTACTED"));
	}

	@Test
	void pausedOrDeletedListingsAndDeletedInquiriesLeaveNoMatches() throws Exception {
		String inquiry = inquiry(agent, "OPEN");
		String paused = listing(otherAgent, "Duraklatılan", "SALE", ANKARA, CANKAYA, 8_000_000, 140, "3+1", true);
		String deleted = listing(otherAgent, "Silinen", "SALE", ANKARA, CANKAYA, 8_100_000, 140, "3+1", true);
		mvc.perform(get("/matches").cookie(agent.accessCookie())).andExpect(jsonPath("$", hasSize(2)));
		mvc.perform(put("/listings/" + paused).with(xsrf()).cookie(otherAgent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content(listingBody("Duraklatılan", "SALE", ANKARA, CANKAYA, 8_000_000, 140, "3+1", true)
				.replace("\"ACTIVE\"", "\"PASSIVE\""))).andExpect(status().isOk());
		mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/listings/" + deleted)
			.with(xsrf()).cookie(otherAgent.accessCookie())).andExpect(status().isNoContent());
		mvc.perform(get("/matches").cookie(agent.accessCookie())).andExpect(jsonPath("$", hasSize(0)));
		listing(otherAgent, "Yeni", "SALE", ANKARA, CANKAYA, 8_000_000, 140, "3+1", true);
		mvc.perform(get("/matches").cookie(agent.accessCookie())).andExpect(jsonPath("$", hasSize(1)));
		mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/inquiries/" + inquiry)
			.with(xsrf()).cookie(agent.accessCookie())).andExpect(status().isNoContent());
		mvc.perform(get("/matches").cookie(admin.accessCookie())).andExpect(jsonPath("$", hasSize(0)));
	}

	private String listing(TestUser user, String title, String deal, int province, Integer district, long price,
			int area, String rooms, boolean mortgage) throws Exception {
		return JsonPath.read(mvc.perform(post("/listings").with(xsrf())
			.cookie(user.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content(listingBody(title, deal, province, district, price, area, rooms, mortgage)))
			.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
	}

	private void update(TestUser user, String id, String title, long price, boolean mortgage) throws Exception {
		mvc.perform(put("/listings/" + id).with(xsrf())
			.cookie(user.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content(listingBody(title, "SALE", ANKARA, CANKAYA, price, 150, "3+1", mortgage)))
			.andExpect(status().isOk());
	}

	private static String listingBody(String title, String deal, int province, Integer district, long price,
			int area, String rooms, boolean mortgage) {
		return "{\"dealType\":\"" + deal + "\",\"propertyType\":\"APARTMENT\",\"title\":\"" + title
				+ "\",\"status\":\"ACTIVE\",\"provinceId\":" + province
				+ (district == null ? "" : ",\"districtId\":" + district) + ",\"price\":" + price + ",\"areaNet\":"
				+ area + ",\"roomType\":\"" + rooms + "\",\"mortgageEligible\":" + mortgage + "}";
	}

	private String inquiryBody(String status) {
		return "{\"customerId\":\"" + customer + "\",\"dealType\":\"SALE\",\"propertyType\":\"APARTMENT\","
				+ "\"provinceId\":" + ANKARA + ",\"districtIds\":[" + CANKAYA + "],\"neighbourhoodIds\":[],"
				+ "\"areaMin\":120,\"areaMax\":180,\"roomTypes\":[\"3+1\"],\"budgetMin\":7000000,"
				+ "\"budgetMax\":9500000,\"mortgage\":true,\"tradeIn\":false,\"status\":\"" + status + "\"}";
	}

	private String inquiry(TestUser user, String status) throws Exception {
		return JsonPath.read(mvc.perform(post("/inquiries").with(xsrf())
			.cookie(user.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content(inquiryBody(status))).andExpect(status().isCreated()).andReturn().getResponse()
			.getContentAsString(), "$.id");
	}

}
