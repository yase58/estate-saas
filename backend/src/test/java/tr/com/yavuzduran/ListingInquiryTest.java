package tr.com.yavuzduran;

import static org.hamcrest.Matchers.contains;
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
import tr.com.yavuzduran.user.Role;

/** Locations, listings and inquiries (#9). */
@IntegrationTest
class ListingInquiryTest {

	static final int ANKARA = 6;

	static final int CANKAYA = 1231;

	static final int ADIYAMAN_GOLBASI = 1354;

	static final byte[] PNG = { (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0x0D, 'I', 'H' };

	@Autowired
	MockMvc mvc;

	@Autowired
	Fixtures fixtures;

	@Autowired
	org.springframework.jdbc.core.JdbcTemplate jdbc;

	TestUser admin;

	TestUser agent;

	TestUser otherAgent;

	TestUser outsider;

	@BeforeEach
	void setUp() {
		FakeSpeechToText.failing = false;
		UUID office = fixtures.office("Emlak");
		admin = fixtures.user(office, Role.TENANT_ADMIN);
		agent = fixtures.user(office, Role.AGENT);
		otherAgent = fixtures.user(office, Role.AGENT);
		outsider = fixtures.user(fixtures.office("Rakip Emlak"), Role.TENANT_ADMIN);
	}

	@Test
	void fixedLocationListAndOfficeNeighbourhoods() throws Exception {
		mvc.perform(get("/locations/provinces").cookie(agent.accessCookie()))
			.andExpect(jsonPath("$", hasSize(81)))
			.andExpect(jsonPath("$[0].name").value("Adana"));
		mvc.perform(get("/locations/provinces/" + ANKARA + "/districts").cookie(agent.accessCookie()))
			.andExpect(jsonPath("$", hasSize(25)))
			.andExpect(jsonPath("$[?(@.id == " + CANKAYA + ")].name", contains("Çankaya")));
		String id = neighbourhood(agent, CANKAYA, "Çukurambar");
		String again = neighbourhood(otherAgent, CANKAYA, " çukurambar ");
		org.assertj.core.api.Assertions.assertThat(again).isEqualTo(id);
		mvc.perform(get("/locations/districts/" + CANKAYA + "/neighbourhoods").cookie(outsider.accessCookie()))
			.andExpect(jsonPath("$", hasSize(0)));
	}

	@Test
	void sharedReferenceDataIsReadOnlyForTheApplication() {
		org.assertj.core.api.Assertions
			.assertThatThrownBy(() -> jdbc.update("update provinces set name = 'X' where id = " + ANKARA))
			.isInstanceOf(org.springframework.dao.DataAccessException.class);
		org.assertj.core.api.Assertions
			.assertThatThrownBy(() -> jdbc.update("delete from districts where id = " + CANKAYA))
			.isInstanceOf(org.springframework.dao.DataAccessException.class);
	}

	@Test
	void listingWritesAreGuardedAcrossOfficesAndAgents() throws Exception {
		String a = listing(agent, null);
		String b = listing(agent, null);
		String imageOfA = image(agent, a);
		String order = "{\"imageIds\":[\"" + imageOfA + "\"]}";
		// another office: 404 everywhere
		mvc.perform(put("/listings/" + a).with(xsrf()).cookie(outsider.accessCookie())
			.contentType(MediaType.APPLICATION_JSON).content(listingBody(ANKARA, CANKAYA, null)))
			.andExpect(status().isNotFound());
		mvc.perform(multipart("/listings/" + a + "/images").file(new MockMultipartFile("image", "a.png", "image/png", PNG))
			.with(xsrf()).cookie(outsider.accessCookie())).andExpect(status().isNotFound());
		mvc.perform(put("/listings/" + a + "/images/order").with(xsrf()).cookie(outsider.accessCookie())
			.contentType(MediaType.APPLICATION_JSON).content(order)).andExpect(status().isNotFound());
		mvc.perform(delete("/listings/" + a + "/images/" + imageOfA).with(xsrf()).cookie(outsider.accessCookie()))
			.andExpect(status().isNotFound());
		mvc.perform(voice("/listings/" + a, "x").cookie(outsider.accessCookie())).andExpect(status().isNotFound());
		// same office, not the listing's agent: 403
		mvc.perform(delete("/listings/" + a).with(xsrf()).cookie(otherAgent.accessCookie()))
			.andExpect(status().isForbidden());
		mvc.perform(put("/listings/" + a + "/description").with(xsrf()).cookie(otherAgent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON).content("{\"description\":\"x\"}"))
			.andExpect(status().isForbidden());
		mvc.perform(put("/listings/" + a + "/images/order").with(xsrf()).cookie(otherAgent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON).content(order)).andExpect(status().isForbidden());
		mvc.perform(delete("/listings/" + a + "/images/" + imageOfA).with(xsrf()).cookie(otherAgent.accessCookie()))
			.andExpect(status().isForbidden());
		// an image is only reached through its own listing
		mvc.perform(get("/listings/" + b + "/images/" + imageOfA).cookie(agent.accessCookie()))
			.andExpect(status().isNotFound());
		mvc.perform(delete("/listings/" + b + "/images/" + imageOfA).with(xsrf()).cookie(agent.accessCookie()))
			.andExpect(status().isNotFound());
		mvc.perform(get("/listings/" + a + "/images/" + imageOfA).cookie(otherAgent.accessCookie()))
			.andExpect(status().isOk());
		// owner assignment: only the admin, only to people of the office
		String withOwner = listingBody(ANKARA, CANKAYA, null).replace("}", ",\"ownerUserId\":\"" + otherAgent.id() + "\"}");
		mvc.perform(put("/listings/" + a).with(xsrf()).cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON).content(withOwner)).andExpect(status().isForbidden());
		String foreignOwner = listingBody(ANKARA, CANKAYA, null).replace("}", ",\"ownerUserId\":\"" + outsider.id() + "\"}");
		mvc.perform(put("/listings/" + a).with(xsrf()).cookie(admin.accessCookie())
			.contentType(MediaType.APPLICATION_JSON).content(foreignOwner)).andExpect(status().isBadRequest());
		mvc.perform(put("/listings/" + a).with(xsrf()).cookie(admin.accessCookie())
			.contentType(MediaType.APPLICATION_JSON).content(withOwner)).andExpect(status().isOk());
		mvc.perform(get("/listings/" + a).cookie(otherAgent.accessCookie())).andExpect(jsonPath("$.canEdit").value(true));
	}

	@Test
	void inquiryWritesAreGuardedAndNeighbourhoodsMustBeTheOffices() throws Exception {
		String customer = customer(agent, "Korunan Talep");
		String id = inquiry(agent, customer, "[]", "[]");
		for (TestUser other : new TestUser[] { otherAgent, outsider }) {
			mvc.perform(put("/inquiries/" + id).with(xsrf()).cookie(other.accessCookie())
				.contentType(MediaType.APPLICATION_JSON).content(inquiryBody(customer, "[]", "[]")))
				.andExpect(status().isNotFound());
			mvc.perform(put("/inquiries/" + id + "/description").with(xsrf()).cookie(other.accessCookie())
				.contentType(MediaType.APPLICATION_JSON).content("{\"description\":\"x\"}"))
				.andExpect(status().isNotFound());
		}
		mvc.perform(post("/inquiries").with(xsrf()).cookie(outsider.accessCookie())
			.contentType(MediaType.APPLICATION_JSON).content(inquiryBody(customer, "[]", "[]")))
			.andExpect(status().isNotFound());
		String foreign = neighbourhood(outsider, CANKAYA, "Bahçelievler");
		mvc.perform(post("/inquiries").with(xsrf()).cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content(inquiryBody(customer, "[" + CANKAYA + "]", "[\"" + foreign + "\"]")))
			.andExpect(status().isBadRequest());
	}

	@Test
	void listingLocationMustBeConsistent() throws Exception {
		mvc.perform(post("/listings").with(xsrf())
			.cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content(listingBody(ANKARA, ADIYAMAN_GOLBASI, null))).andExpect(status().isBadRequest());
		// another office's neighbourhood id is unknown here
		String foreign = neighbourhood(outsider, CANKAYA, "Kızılay");
		mvc.perform(post("/listings").with(xsrf())
			.cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content(listingBody(ANKARA, CANKAYA, foreign))).andExpect(status().isBadRequest());
	}

	@Test
	void theOfficeSeesListingsButOnlyItsAgentOrAdminChangesThem() throws Exception {
		String hood = neighbourhood(agent, CANKAYA, "Çukurambar");
		String id = listing(agent, hood);
		mvc.perform(get("/listings/" + id).cookie(otherAgent.accessCookie()))
			.andExpect(jsonPath("$.location.province").value("Ankara"))
			.andExpect(jsonPath("$.location.district").value("Çankaya"))
			.andExpect(jsonPath("$.location.neighbourhood").value("Çukurambar"))
			.andExpect(jsonPath("$.contactPhone").value("+905321112233"))
			.andExpect(jsonPath("$.canEdit").value(false));
		mvc.perform(put("/listings/" + id).with(xsrf())
			.cookie(otherAgent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content(listingBody(ANKARA, CANKAYA, hood))).andExpect(status().isForbidden());
		mvc.perform(multipart("/listings/" + id + "/images").file(new MockMultipartFile("image", "a.png", "image/png", PNG))
			.with(xsrf())
			.cookie(otherAgent.accessCookie())).andExpect(status().isForbidden());
		mvc.perform(put("/listings/" + id).with(xsrf())
			.cookie(admin.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content(listingBody(ANKARA, CANKAYA, hood))).andExpect(status().isOk());
		mvc.perform(get("/listings").param("districtId", String.valueOf(CANKAYA)).cookie(otherAgent.accessCookie()))
			.andExpect(jsonPath("$.total").value(1));
		mvc.perform(get("/listings").param("q", "cukurambar").cookie(otherAgent.accessCookie()))
			.andExpect(jsonPath("$.total").value(1));
	}

	@Test
	void otherOfficesCannotReachListings() throws Exception {
		String id = listing(agent, null);
		String image = JsonPath.read(mvc.perform(multipart("/listings/" + id + "/images")
			.file(new MockMultipartFile("image", "a.png", "image/png", PNG))
			.with(xsrf())
			.cookie(agent.accessCookie())).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(),
				"$.id");
		mvc.perform(get("/listings/" + id).cookie(outsider.accessCookie())).andExpect(status().isNotFound());
		mvc.perform(get("/listings").cookie(outsider.accessCookie())).andExpect(jsonPath("$.total").value(0));
		mvc.perform(get("/listings/" + id + "/images/" + image).cookie(outsider.accessCookie()))
			.andExpect(status().isNotFound());
		mvc.perform(put("/listings/" + id + "/description").with(xsrf())
			.cookie(outsider.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"description\":\"x\"}")).andExpect(status().isNotFound());
		mvc.perform(delete("/listings/" + id).with(xsrf()).cookie(outsider.accessCookie()))
			.andExpect(status().isNotFound());
		mvc.perform(get("/listings/" + id + "/voice-notes").cookie(outsider.accessCookie()))
			.andExpect(status().isNotFound());
		mvc.perform(delete("/listings/" + id).with(xsrf()).cookie(agent.accessCookie()))
			.andExpect(status().isNoContent());
	}

	@Test
	void spokenListingDescriptionNeedsEditRights() throws Exception {
		String id = listing(agent, null);
		mvc.perform(voice("/listings/" + id, "x").cookie(otherAgent.accessCookie())).andExpect(status().isForbidden());
		String note = JsonPath.read(mvc.perform(voice("/listings/" + id, "Güney cephe, ferah salon.")
			.cookie(agent.accessCookie())).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(),
				"$.id");
		await("/listings/" + id, note, agent);
		mvc.perform(get("/listings/" + id).cookie(otherAgent.accessCookie()))
			.andExpect(jsonPath("$.description").value(org.hamcrest.Matchers.endsWith("Sesli anlatım] Güney cephe, ferah salon.")));
	}

	@Test
	void inquiriesAreSeenLikeTheirCustomerAndFollowAReassignment() throws Exception {
		String customer = customer(agent, "Talep Sahibi");
		String hood = neighbourhood(agent, CANKAYA, "Ayrancı");
		String id = inquiry(agent, customer, "[" + CANKAYA + "]", "[\"" + hood + "\"]");
		mvc.perform(get("/inquiries/" + id).cookie(agent.accessCookie()))
			.andExpect(jsonPath("$.customerName").value("Talep Sahibi"))
			.andExpect(jsonPath("$.locationText").value("Ayrancı, Çankaya / Ankara"))
			.andExpect(jsonPath("$.roomTypes", contains("2+1", "3+1")));
		for (TestUser other : new TestUser[] { otherAgent, outsider }) {
			mvc.perform(get("/inquiries/" + id).cookie(other.accessCookie())).andExpect(status().isNotFound());
			mvc.perform(get("/inquiries/" + id + "/voice-notes").cookie(other.accessCookie()))
				.andExpect(status().isNotFound());
			mvc.perform(voice("/inquiries/" + id, "x").cookie(other.accessCookie())).andExpect(status().isNotFound());
			mvc.perform(delete("/inquiries/" + id).with(xsrf()).cookie(other.accessCookie()))
				.andExpect(status().isNotFound());
		}
		mvc.perform(get("/inquiries").cookie(otherAgent.accessCookie())).andExpect(jsonPath("$", hasSize(0)));
		// an agent cannot file an inquiry for someone else's customer
		mvc.perform(post("/inquiries").with(xsrf())
			.cookie(otherAgent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content(inquiryBody(customer, "[]", "[]"))).andExpect(status().isNotFound());

		mvc.perform(put("/customers/" + customer).with(xsrf())
			.cookie(admin.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"fullName\":\"Talep Sahibi\",\"temperature\":\"WARM\",\"score\":50,\"ownerUserId\":\""
					+ otherAgent.id() + "\"}")).andExpect(status().isOk());
		mvc.perform(get("/inquiries/" + id).cookie(otherAgent.accessCookie())).andExpect(status().isOk());
		mvc.perform(get("/inquiries/" + id).cookie(agent.accessCookie())).andExpect(status().isNotFound());
	}

	@Test
	void spokenInquiryIsAppendedAndGoesWithTheCustomer() throws Exception {
		String customer = customer(agent, "Sesli Talep");
		String id = inquiry(agent, customer, "[]", "[]");
		String note = JsonPath.read(mvc.perform(voice("/inquiries/" + id, "Okula yakın olsun.")
			.cookie(agent.accessCookie())).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(),
				"$.id");
		await("/inquiries/" + id, note, agent);
		mvc.perform(get("/inquiries/" + id).cookie(agent.accessCookie()))
			.andExpect(jsonPath("$.description").value(org.hamcrest.Matchers.endsWith("Okula yakın olsun.")));
		mvc.perform(delete("/customers/" + customer).with(xsrf()).cookie(agent.accessCookie()))
			.andExpect(status().isNoContent());
		mvc.perform(get("/inquiries/" + id).cookie(agent.accessCookie())).andExpect(status().isNotFound());
		Integer notes = tr.com.yavuzduran.tenant.TenantContext.call(agent.tenantId(), () -> jdbc
			.queryForObject("select count(*) from voice_notes where subject_id = ?::uuid", Integer.class, id));
		org.assertj.core.api.Assertions.assertThat(notes).isZero();
	}

	@Test
	void inquiryDistrictsMustBelongToTheProvince() throws Exception {
		String customer = customer(agent, "Yanlış İlçe");
		mvc.perform(post("/inquiries").with(xsrf())
			.cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content(inquiryBody(customer, "[" + ADIYAMAN_GOLBASI + "]", "[]"))).andExpect(status().isBadRequest());
	}

	private String neighbourhood(TestUser user, int district, String name) throws Exception {
		return JsonPath.read(mvc.perform(post("/locations/districts/" + district + "/neighbourhoods").with(xsrf())
			.cookie(user.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"name\":\"" + name + "\"}")).andExpect(status().isOk()).andReturn().getResponse()
			.getContentAsString(), "$.id");
	}

	private String image(TestUser user, String listingId) throws Exception {
		return JsonPath.read(mvc.perform(multipart("/listings/" + listingId + "/images")
			.file(new MockMultipartFile("image", "a.png", "image/png", PNG))
			.with(xsrf())
			.cookie(user.accessCookie())).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(),
				"$.id");
	}

	private static String listingBody(int province, int district, String hood) {
		return "{\"dealType\":\"SALE\",\"propertyType\":\"APARTMENT\",\"title\":\"Çukurambar 3+1 site içi\","
				+ "\"status\":\"ACTIVE\",\"contactName\":\"Ev Sahibi\",\"contactPhone\":\"0532 111 22 33\","
				+ "\"provinceId\":" + province + ",\"districtId\":" + district
				+ (hood == null ? "" : ",\"neighbourhoodId\":\"" + hood + "\"")
				+ ",\"address\":\"Çukurambar Mah.\",\"price\":8500000,\"areaGross\":160,\"areaNet\":140,"
				+ "\"roomType\":\"3 + 1\",\"deedStatus\":\"CONDOMINIUM\",\"facades\":[\"SOUTH\",\"WEST\"],"
				+ "\"mortgageEligible\":true}";
	}

	private String listing(TestUser user, String hood) throws Exception {
		return JsonPath.read(mvc.perform(post("/listings").with(xsrf())
			.cookie(user.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content(listingBody(ANKARA, CANKAYA, hood))).andExpect(status().isCreated()).andReturn().getResponse()
			.getContentAsString(), "$.id");
	}

	private String customer(TestUser user, String name) throws Exception {
		return JsonPath.read(mvc.perform(post("/customers").with(xsrf())
			.cookie(user.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"fullName\":\"" + name + "\",\"temperature\":\"WARM\",\"score\":50}"))
			.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
	}

	private static String inquiryBody(String customer, String districts, String hoods) {
		return "{\"customerId\":\"" + customer + "\",\"dealType\":\"SALE\",\"propertyType\":\"APARTMENT\","
				+ "\"provinceId\":" + ANKARA + ",\"districtIds\":" + districts + ",\"neighbourhoodIds\":" + hoods
				+ ",\"areaMin\":110,\"areaMax\":170,\"roomTypes\":[\"2+1\",\"3 + 1\",\"2+1\"],"
				+ "\"budgetMin\":5000000,\"budgetMax\":9000000,\"mortgage\":true,\"tradeIn\":false,"
				+ "\"urgencyNote\":\"Okullar açılmadan\",\"status\":\"OPEN\"}";
	}

	private String inquiry(TestUser user, String customer, String districts, String hoods) throws Exception {
		return JsonPath.read(mvc.perform(post("/inquiries").with(xsrf())
			.cookie(user.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content(inquiryBody(customer, districts, hoods))).andExpect(status().isCreated()).andReturn()
			.getResponse().getContentAsString(), "$.id");
	}

	private org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder voice(String base,
			String content) {
		var builder = multipart(base + "/voice-notes").file(new MockMultipartFile("audio", "a.webm", "audio/webm",
				content.getBytes(StandardCharsets.UTF_8)));
		builder.with(xsrf());
		return builder;
	}

	private void await(String base, String id, TestUser user) throws Exception {
		Instant deadline = Instant.now().plus(Duration.ofSeconds(45));
		while (Instant.now().isBefore(deadline)) {
			String json = mvc.perform(get(base + "/voice-notes").cookie(user.accessCookie()))
				.andReturn()
				.getResponse()
				.getContentAsString();
			var status = JsonPath.<List<String>>read(json, "$[?(@.id == '" + id + "')].transcriptStatus");
			if (status.contains("DONE")) {
				return;
			}
			Thread.sleep(250);
		}
		throw new AssertionError("voice note " + id + " not transcribed");
	}

}
