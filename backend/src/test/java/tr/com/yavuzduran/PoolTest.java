package tr.com.yavuzduran;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static tr.com.yavuzduran.support.Fixtures.xsrf;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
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

/** Shared pool between offices: visibility, cross-office matches, contact requests (#16). */
@IntegrationTest
class PoolTest {

	static final int ANKARA = 6;

	static final int CANKAYA = 1231;

	@Autowired
	MockMvc mvc;

	@Autowired
	Fixtures fixtures;

	TestUser sellerAgent;

	TestUser sellerColleague;

	TestUser sellerAdmin;

	TestUser buyerAgent;

	TestUser bystander;

	TestUser buyerColleague;

	@Autowired
	org.springframework.jdbc.core.JdbcTemplate jdbc;

	String customer;

	@BeforeEach
	void setUp() throws Exception {
		UUID seller = fixtures.office("Satıcı Ofis");
		sellerAgent = fixtures.user(seller, Role.AGENT);
		sellerColleague = fixtures.user(seller, Role.AGENT);
		sellerAdmin = fixtures.user(seller, Role.TENANT_ADMIN);
		buyerAgent = fixtures.user(fixtures.office("Alıcı Ofis"), Role.AGENT);
		buyerColleague = fixtures.user(buyerAgent.tenantId(), Role.AGENT);
		bystander = fixtures.user(fixtures.office("Üçüncü Ofis"), Role.TENANT_ADMIN);
		customer = JsonPath.read(mvc.perform(post("/customers").with(xsrf())
			.cookie(buyerAgent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"fullName\":\"Gizli Alıcı\",\"phone\":\"05320001122\",\"temperature\":\"HOT\",\"score\":80}"))
			.andReturn().getResponse().getContentAsString(), "$.id");
	}

	@Test
	void maskedListingShowsNoContactAndMatchesOtherOfficesInquiries() throws Exception {
		String inquiry = inquiry(buyerAgent, "PRIVATE");
		String listing = listing(sellerAgent, "Çankaya 3+1 bahçeli", "POOL_MASKED");
		String privateListing = listing(sellerAgent, "Ofise özel", "PRIVATE");

		var pool = mvc.perform(get("/pool/listings").cookie(buyerAgent.accessCookie()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[*].id", hasItem(listing)))
			.andExpect(jsonPath("$[*].id", not(hasItem(privateListing))))
			.andExpect(content().string(not(containsString("Ev Sahibi"))))
			.andExpect(content().string(not(containsString("5559998877"))))
			.andExpect(content().string(not(containsString("Gizli sokak"))))
			.andReturn().getResponse().getContentAsString();
		for (String field : new String[] { "officeName", "agentName", "agentEmail" }) {
			List<Object> values = JsonPath.read(pool, "$[?(@.id == '" + listing + "')]." + field);
			org.assertj.core.api.Assertions.assertThat(values).as(field).containsOnlyNulls();
		}
		// an office does not see its own records in the pool
		mvc.perform(get("/pool/listings").cookie(sellerAgent.accessCookie()))
			.andExpect(jsonPath("$[*].id", not(hasItem(listing))));

		// the buyer office learns about the match (the listing was saved after the inquiry: a job in its office)
		awaitPoolMatch(buyerAgent, listing);
		mvc.perform(get("/pool/matches").param("inquiryId", inquiry).cookie(buyerAgent.accessCookie()))
			.andExpect(jsonPath("$[0].listing.id").value(listing))
			.andExpect(jsonPath("$[0].listing.officeName").doesNotExist())
			.andExpect(jsonPath("$[0].customerName").value("Gizli Alıcı"));
		// a colleague of the buyer agent neither sees nor changes it
		String matchId = JsonPath.read(mvc.perform(get("/pool/matches").param("inquiryId", inquiry)
			.cookie(buyerAgent.accessCookie())).andReturn().getResponse().getContentAsString(), "$[0].id");
		mvc.perform(get("/pool/matches").cookie(buyerColleague.accessCookie())).andExpect(jsonPath("$").isEmpty());
		mvc.perform(put("/pool/matches/" + matchId + "/status").with(xsrf())
			.cookie(buyerColleague.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"status\":\"CONTACTED\"}")).andExpect(status().isNotFound());
		// other offices see neither the match nor the buyer's customer
		mvc.perform(get("/pool/matches").cookie(sellerAdmin.accessCookie())).andExpect(jsonPath("$").isEmpty());
		mvc.perform(get("/pool/matches").cookie(bystander.accessCookie())).andExpect(jsonPath("$").isEmpty());
	}

	@Test
	void contactRequestRevealsTheHolderOnlyAfterTheOwnerAccepts() throws Exception {
		String listing = listing(sellerAgent, "Maskeli ilan", "POOL_MASKED");
		String request = JsonPath.read(mvc.perform(post("/pool/contact-requests").with(xsrf())
			.cookie(buyerAgent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"subjectType\":\"LISTING\",\"subjectId\":\"" + listing + "\",\"message\":\"Alıcım var\"}"))
			.andExpect(status().isCreated())
			.andReturn().getResponse().getContentAsString(), "$.id");
		// one open request per record
		mvc.perform(post("/pool/contact-requests").with(xsrf())
			.cookie(buyerAgent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"subjectType\":\"LISTING\",\"subjectId\":\"" + listing + "\"}"))
			.andExpect(status().isConflict());
		// own records cannot be requested
		mvc.perform(post("/pool/contact-requests").with(xsrf())
			.cookie(sellerColleague.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"subjectType\":\"LISTING\",\"subjectId\":\"" + listing + "\"}"))
			.andExpect(status().isNotFound());

		mvc.perform(get("/pool/contact-requests").cookie(sellerAgent.accessCookie()))
			.andExpect(jsonPath("$[0].incoming").value(true))
			.andExpect(jsonPath("$[0].requesterOffice").value("Alıcı Ofis"));
		// a colleague who does not hold the listing neither sees nor answers it; nor does a third office
		mvc.perform(get("/pool/contact-requests").cookie(sellerColleague.accessCookie()))
			.andExpect(jsonPath("$").isEmpty());
		mvc.perform(post("/pool/contact-requests/" + request + "/answer").with(xsrf())
			.cookie(sellerColleague.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"accept\":true}")).andExpect(status().isNotFound());
		mvc.perform(get("/pool/contact-requests").cookie(bystander.accessCookie())).andExpect(jsonPath("$").isEmpty());
		mvc.perform(get("/pool/contact-requests").cookie(buyerColleague.accessCookie())).andExpect(jsonPath("$").isEmpty());
		mvc.perform(post("/pool/contact-requests/" + request + "/answer").with(xsrf())
			.cookie(bystander.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"accept\":true}")).andExpect(status().isNotFound());
		// the requester cannot answer its own request
		mvc.perform(post("/pool/contact-requests/" + request + "/answer").with(xsrf())
			.cookie(buyerAgent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"accept\":true}")).andExpect(status().isNotFound());

		mvc.perform(get("/pool/listings/" + listing).cookie(buyerAgent.accessCookie()))
			.andExpect(jsonPath("$.contactRequest").value("PENDING"))
			.andExpect(jsonPath("$.officeName").doesNotExist());
		mvc.perform(post("/pool/contact-requests/" + request + "/answer").with(xsrf())
			.cookie(sellerAgent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"accept\":true,\"note\":\"Arayın\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("ACCEPTED"));
		mvc.perform(get("/pool/listings/" + listing).cookie(buyerAgent.accessCookie()))
			.andExpect(jsonPath("$.contactRequest").value("ACCEPTED"))
			.andExpect(jsonPath("$.officeName").value("Satıcı Ofis"))
			.andExpect(jsonPath("$.agentEmail").value(sellerAgent.email()));
		mvc.perform(post("/pool/contact-requests/" + request + "/answer").with(xsrf())
			.cookie(sellerAgent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"accept\":false}")).andExpect(status().isBadRequest());
	}

	@Test
	void openRecordsShowTheOfficeAndInquiriesNeverTheCustomer() throws Exception {
		String listing = listing(sellerAgent, "Açık ilan", "POOL_OPEN");
		mvc.perform(get("/pool/listings/" + listing).cookie(buyerAgent.accessCookie()))
			.andExpect(jsonPath("$.officeName").value("Satıcı Ofis"))
			.andExpect(jsonPath("$.agentEmail").value(sellerAgent.email()));
		String inquiry = inquiry(buyerAgent, "POOL_OPEN");
		mvc.perform(get("/pool/inquiries").cookie(sellerAgent.accessCookie()))
			.andExpect(jsonPath("$[?(@.id == '" + inquiry + "')].officeName", hasItem("Alıcı Ofis")))
			.andExpect(content().string(not(containsString("Gizli Alıcı"))))
			.andExpect(content().string(not(containsString("5320001122"))));
		// back to private: gone from the pool
		mvc.perform(put("/inquiries/" + inquiry).with(xsrf())
			.cookie(buyerAgent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content(inquiryBody("PRIVATE"))).andExpect(status().isOk());
		mvc.perform(get("/pool/inquiries").cookie(sellerAgent.accessCookie()))
			.andExpect(jsonPath("$[*].id", not(hasItem(inquiry))));
	}

	@Test
	void maskedInquiryHidesTheOffice() throws Exception {
		String inquiry = inquiry(buyerAgent, "POOL_MASKED");
		String json = mvc.perform(get("/pool/inquiries").cookie(sellerAgent.accessCookie()))
			.andExpect(jsonPath("$[*].id", hasItem(inquiry)))
			.andReturn().getResponse().getContentAsString();
		List<Object> offices = JsonPath.read(json, "$[?(@.id == '" + inquiry + "')].officeName");
		org.assertj.core.api.Assertions.assertThat(offices).containsOnlyNulls();
	}

	@Test
	void theDatabaseRejectsForgedOrRewrittenContactRequests() throws Exception {
		String privateListing = listing(sellerAgent, "Özel", "PRIVATE");
		String pooled = listing(sellerAgent, "Havuzda", "POOL_MASKED");
		UUID buyer = buyerAgent.tenantId();
		UUID seller = sellerAgent.tenantId();
		String insert = "insert into contact_requests (id, tenant_id, requester_user_id, requester_name, "
				+ "requester_email, requester_office, target_tenant_id, subject_type, subject_id, subject_title, status) "
				+ "values (?, ?, ?, 'X', 'x@x', 'X', ?, 'LISTING', ?, 'T', ?)";
		// a record that is not in the pool, and a pre-accepted request, are refused by RLS
		org.assertj.core.api.Assertions.assertThatThrownBy(() -> tr.com.yavuzduran.tenant.TenantContext.call(buyer,
				() -> jdbc.update(insert, UUID.randomUUID(), buyer, buyerAgent.id(), seller, UUID.fromString(privateListing),
						"PENDING"))).isInstanceOf(org.springframework.dao.DataAccessException.class);
		org.assertj.core.api.Assertions.assertThatThrownBy(() -> tr.com.yavuzduran.tenant.TenantContext.call(buyer,
				() -> jdbc.update(insert, UUID.randomUUID(), buyer, buyerAgent.id(), seller, UUID.fromString(pooled),
						"ACCEPTED"))).isInstanceOf(org.springframework.dao.DataAccessException.class);
		UUID id = UUID.randomUUID();
		tr.com.yavuzduran.tenant.TenantContext.call(buyer, () -> jdbc.update(insert, id, buyer, buyerAgent.id(), seller,
				UUID.fromString(pooled), "PENDING"));
		// the requester cannot answer it, nobody can move it to another office or delete it
		org.assertj.core.api.Assertions.assertThat(tr.com.yavuzduran.tenant.TenantContext.call(buyer,
				() -> jdbc.update("update contact_requests set status = 'ACCEPTED' where id = ?", id))).isZero();
		org.assertj.core.api.Assertions.assertThatThrownBy(() -> tr.com.yavuzduran.tenant.TenantContext.call(seller,
				() -> jdbc.update("update contact_requests set tenant_id = ? where id = ?", seller, id)))
			.isInstanceOf(org.springframework.dao.DataAccessException.class);
		org.assertj.core.api.Assertions.assertThatThrownBy(() -> tr.com.yavuzduran.tenant.TenantContext.call(seller,
				() -> jdbc.update("delete from contact_requests where id = ?", id)))
			.isInstanceOf(org.springframework.dao.DataAccessException.class);
		// answered once, then final
		tr.com.yavuzduran.tenant.TenantContext.call(seller,
				() -> jdbc.update("update contact_requests set status = 'DECLINED' where id = ?", id));
		org.assertj.core.api.Assertions.assertThatThrownBy(() -> tr.com.yavuzduran.tenant.TenantContext.call(seller,
				() -> jdbc.update("update contact_requests set status = 'ACCEPTED' where id = ?", id)))
			.isInstanceOf(org.springframework.dao.DataAccessException.class);
	}

	private void awaitPoolMatch(TestUser user, String listingId) throws Exception {
		Instant deadline = Instant.now().plus(Duration.ofSeconds(45));
		while (Instant.now().isBefore(deadline)) {
			String json = mvc.perform(get("/pool/matches").cookie(user.accessCookie()))
				.andReturn().getResponse().getContentAsString();
			List<String> ids = JsonPath.read(json, "$[*].listing.id");
			if (ids.contains(listingId)) {
				return;
			}
			Thread.sleep(250);
		}
		throw new AssertionError("pool match not computed");
	}

	private String listing(TestUser user, String title, String visibility) throws Exception {
		return JsonPath.read(mvc.perform(post("/listings").with(xsrf())
			.cookie(user.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"dealType\":\"SALE\",\"propertyType\":\"APARTMENT\",\"title\":\"" + title
					+ "\",\"status\":\"ACTIVE\",\"provinceId\":" + ANKARA + ",\"districtId\":" + CANKAYA
					+ ",\"price\":8000000,\"areaNet\":150,\"roomType\":\"3+1\",\"mortgageEligible\":true,"
					+ "\"contactName\":\"Ev Sahibi\",\"contactPhone\":\"05559998877\",\"address\":\"Gizli sokak 5\","
					+ "\"visibility\":\"" + visibility + "\"}"))
			.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
	}

	private String inquiryBody(String visibility) {
		return "{\"customerId\":\"" + customer + "\",\"dealType\":\"SALE\",\"propertyType\":\"APARTMENT\","
				+ "\"provinceId\":" + ANKARA + ",\"districtIds\":[" + CANKAYA + "],\"neighbourhoodIds\":[],"
				+ "\"areaMin\":120,\"areaMax\":180,\"roomTypes\":[\"3+1\"],\"budgetMin\":7000000,"
				+ "\"budgetMax\":9500000,\"mortgage\":true,\"tradeIn\":false,\"status\":\"OPEN\",\"visibility\":\""
				+ visibility + "\"}";
	}

	private String inquiry(TestUser user, String visibility) throws Exception {
		return JsonPath.read(mvc.perform(post("/inquiries").with(xsrf())
			.cookie(user.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content(inquiryBody(visibility))).andExpect(status().isCreated()).andReturn().getResponse()
			.getContentAsString(), "$.id");
	}

}
