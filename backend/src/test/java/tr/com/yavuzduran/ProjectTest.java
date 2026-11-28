package tr.com.yavuzduran;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static tr.com.yavuzduran.support.Fixtures.xsrf;

import java.util.Arrays;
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

/** Projects, gallery and the customer link through tags (#7). */
@IntegrationTest
class ProjectTest {

	static final byte[] PNG = { (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0x0D, 'I', 'H' };

	static final byte[] JPEG = { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0x10, 'J', 'F', 'I', 'F', 0,
			1, 1 };

	@Autowired
	MockMvc mvc;

	@Autowired
	Fixtures fixtures;

	TestUser admin;

	TestUser agent;

	TestUser outsider;

	@BeforeEach
	void setUp() {
		UUID office = fixtures.office("Proje Ofisi");
		admin = fixtures.user(office, Role.TENANT_ADMIN);
		agent = fixtures.user(office, Role.AGENT);
		outsider = fixtures.user(fixtures.office("Rakip"), Role.TENANT_ADMIN);
	}

	@Test
	void agentCreatesAProjectTheWholeOfficeSees() throws Exception {
		String id = create(agent, "Cuse 1070", "RESIDENTIAL");
		mvc.perform(get("/projects/" + id).cookie(admin.accessCookie()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.name").value("Cuse 1070"))
			.andExpect(jsonPath("$.roomTypes", contains("2+1", "3+1")))
			.andExpect(jsonPath("$.priceMin").value(4500000))
			.andExpect(jsonPath("$.deliveryDate").value("2027-06-30"));
		mvc.perform(get("/projects").param("category", "RESIDENTIAL").cookie(admin.accessCookie()))
			.andExpect(jsonPath("$[*].name", contains("Cuse 1070")));
		mvc.perform(get("/projects").param("category", "VILLA").cookie(admin.accessCookie()))
			.andExpect(jsonPath("$", hasSize(0)));
	}

	@Test
	void namesAreUniquePerOfficeIgnoringCase() throws Exception {
		create(agent, "İncek Royal", "RESIDENTIAL");
		mvc.perform(post("/projects").with(xsrf())
			.cookie(admin.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content(body("incek royal", "VILLA"))).andExpect(status().isConflict());
		// another office may use the same name
		create(outsider, "İncek Royal", "RESIDENTIAL");
	}

	@Test
	void otherOfficesCannotSeeOrChangeProjects() throws Exception {
		String id = create(agent, "Gizli Proje", "COMMERCIAL");
		String imageId = uploadImage(agent, id, PNG);
		mvc.perform(get("/projects/" + id).cookie(outsider.accessCookie())).andExpect(status().isNotFound());
		mvc.perform(get("/projects").cookie(outsider.accessCookie())).andExpect(jsonPath("$", hasSize(0)));
		mvc.perform(put("/projects/" + id).with(xsrf())
			.cookie(outsider.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content(body("Ele geçirildi", "COMMERCIAL"))).andExpect(status().isNotFound());
		mvc.perform(get("/projects/" + id + "/images/" + imageId).cookie(outsider.accessCookie()))
			.andExpect(status().isNotFound());
		mvc.perform(multipart("/projects/" + id + "/images").file(new MockMultipartFile("image", "a.png", "image/png", PNG))
			.with(xsrf())
			.cookie(outsider.accessCookie())).andExpect(status().isNotFound());
		mvc.perform(delete("/projects/" + id + "/images/" + imageId).with(xsrf()).cookie(outsider.accessCookie()))
			.andExpect(status().isNotFound());
		mvc.perform(delete("/projects/" + id).with(xsrf()).cookie(outsider.accessCookie()))
			.andExpect(status().isNotFound());
		mvc.perform(put("/projects/" + id + "/description").with(xsrf())
			.cookie(outsider.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"description\":\"x\"}")).andExpect(status().isNotFound());
		mvc.perform(put("/projects/" + id + "/images/order").with(xsrf())
			.cookie(outsider.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"imageIds\":[\"" + imageId + "\"]}")).andExpect(status().isNotFound());
		mvc.perform(get("/projects/" + id).cookie(agent.accessCookie()))
			.andExpect(jsonPath("$.name").value("Gizli Proje"))
			.andExpect(jsonPath("$.description").value(""))
			.andExpect(jsonPath("$.images", hasSize(1)));
	}

	@Test
	void anImageIsOnlyReachedThroughItsOwnProject() throws Exception {
		String a = create(agent, "A Projesi", "RESIDENTIAL");
		String b = create(agent, "B Projesi", "RESIDENTIAL");
		String imageOfB = uploadImage(agent, b, PNG);
		mvc.perform(get("/projects/" + a + "/images/" + imageOfB).cookie(agent.accessCookie()))
			.andExpect(status().isNotFound());
		mvc.perform(delete("/projects/" + a + "/images/" + imageOfB).with(xsrf()).cookie(agent.accessCookie()))
			.andExpect(status().isNotFound());
		mvc.perform(get("/projects/" + b + "/images/" + imageOfB).cookie(agent.accessCookie()))
			.andExpect(status().isOk());
	}

	@Test
	void renamesAndCategoryFiltersStayInsideTheOffice() throws Exception {
		String id = create(agent, "Ortak Ad", "RESIDENTIAL");
		create(outsider, "Rakip Konut", "RESIDENTIAL");
		var outsiderAgent = fixtures.user(outsider.tenantId(), Role.AGENT);
		customer(outsiderAgent, "Rakip Müşterisi", "[\"Ortak Ad\"]");
		customer(outsiderAgent, "Rakip Konutçu", "[\"Rakip Konut\"]");
		customer(agent, "Bizim Müşteri", "[\"ortak ad\"]");
		customer(agent, "Bizim Rakipçi", "[\"Rakip Konut\"]");
		var otherAgent = fixtures.user(agent.tenantId(), Role.AGENT);
		customer(otherAgent, "Diğer Danışmanın", "[\"Ortak Ad\"]");

		// tags match the project name in any case; only our office's project names count; agents see only theirs
		mvc.perform(get("/customers").param("projectCategory", "RESIDENTIAL").cookie(agent.accessCookie()))
			.andExpect(jsonPath("$.items[*].fullName", contains("Bizim Müşteri")));
		mvc.perform(get("/customers").param("projectCategory", "RESIDENTIAL").cookie(admin.accessCookie()))
			.andExpect(jsonPath("$.items", hasSize(2)));

		mvc.perform(put("/projects/" + id).with(xsrf())
			.cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content(body("Yeni Ad", "RESIDENTIAL"))).andExpect(status().isOk());
		mvc.perform(get("/customers").param("tag", "Yeni Ad").cookie(admin.accessCookie()))
			.andExpect(jsonPath("$.items", hasSize(2)));
		mvc.perform(get("/customers").param("tag", "Ortak Ad").cookie(outsiderAgent.accessCookie()))
			.andExpect(jsonPath("$.items[*].fullName", contains("Rakip Müşterisi")));
	}

	@Test
	void galleryKeepsOrderAndServesTheDetectedType() throws Exception {
		String id = create(agent, "Galeri", "RESIDENTIAL");
		String first = uploadImage(agent, id, PNG);
		String second = uploadImage(agent, id, JPEG);
		mvc.perform(get("/projects/" + id + "/images/" + second).cookie(admin.accessCookie()))
			.andExpect(status().isOk())
			.andExpect(content().contentType("image/jpeg"))
			.andExpect(header().string("X-Content-Type-Options", "nosniff"))
			.andExpect(content().bytes(JPEG));
		mvc.perform(put("/projects/" + id + "/images/order").with(xsrf())
			.cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"imageIds\":[\"" + second + "\",\"" + first + "\"]}")).andExpect(status().isOk());
		mvc.perform(get("/projects/" + id).cookie(agent.accessCookie()))
			.andExpect(jsonPath("$.images[*].id", contains(second, first)));
		mvc.perform(put("/projects/" + id + "/images/order").with(xsrf())
			.cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"imageIds\":[\"" + second + "\"]}")).andExpect(status().isBadRequest());
		mvc.perform(delete("/projects/" + id + "/images/" + second).with(xsrf()).cookie(agent.accessCookie()))
			.andExpect(status().isNoContent());
		mvc.perform(get("/projects/" + id).cookie(agent.accessCookie()))
			.andExpect(jsonPath("$.images[*].id", contains(first)));
	}

	@Test
	void filesThatAreNotImagesAreRejectedWhateverTheClaimedType() throws Exception {
		String id = create(agent, "Sahte", "RESIDENTIAL");
		byte[] html = "<html><script>alert(1)</script></html>".getBytes();
		mvc.perform(multipart("/projects/" + id + "/images").file(new MockMultipartFile("image", "a.png", "image/png", html))
			.with(xsrf())
			.cookie(agent.accessCookie())).andExpect(status().isBadRequest());
	}

	@Test
	void onlyTheOfficeAdminDeletesAProject() throws Exception {
		String id = create(agent, "Silinecek", "LAND");
		uploadImage(agent, id, PNG);
		mvc.perform(delete("/projects/" + id).with(xsrf()).cookie(agent.accessCookie()))
			.andExpect(status().isForbidden());
		mvc.perform(delete("/projects/" + id).with(xsrf()).cookie(admin.accessCookie()))
			.andExpect(status().isNoContent());
		mvc.perform(get("/projects/" + id).cookie(admin.accessCookie())).andExpect(status().isNotFound());
	}

	@Test
	void customersFollowARenamedProjectAndFilterByCategory() throws Exception {
		String id = create(agent, "Deniz Konutları", "RESIDENTIAL");
		create(agent, "Plaza", "COMMERCIAL");
		customer(agent, "Ayşe Deniz", "[\"Deniz Konutları\",\"acil\"]");
		customer(admin, "Mehmet Plaza", "[\"Plaza\"]");
		customer(agent, "Etiketsiz", "[]");

		mvc.perform(get("/customers").param("projectCategory", "RESIDENTIAL").cookie(admin.accessCookie()))
			.andExpect(jsonPath("$.items[*].fullName", contains("Ayşe Deniz")));
		mvc.perform(get("/customers").param("projectCategory", "VILLA").cookie(admin.accessCookie()))
			.andExpect(jsonPath("$.items", hasSize(0)));

		mvc.perform(put("/projects/" + id).with(xsrf())
			.cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content(body("Deniz Evleri", "RESIDENTIAL"))).andExpect(status().isOk());
		mvc.perform(get("/customers").param("tag", "Deniz Evleri").cookie(agent.accessCookie()))
			.andExpect(jsonPath("$.items[*].fullName", contains("Ayşe Deniz")))
			.andExpect(jsonPath("$.items[0].tags", contains("Deniz Evleri", "acil")));
	}

	@Test
	void descriptionCanBeEdited() throws Exception {
		String id = create(agent, "Açıklamalı", "MIXED");
		mvc.perform(put("/projects/" + id + "/description").with(xsrf())
			.cookie(agent.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"description\":\"Denize 300 m.\"}"))
			.andExpect(jsonPath("$.description").value("Denize 300 m."));
	}

	private String create(TestUser user, String name, String category) throws Exception {
		return JsonPath.read(mvc.perform(post("/projects").with(xsrf())
			.cookie(user.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content(body(name, category)))
			.andExpect(status().isCreated())
			.andReturn()
			.getResponse()
			.getContentAsString(), "$.id");
	}

	private static String body(String name, String category) {
		return "{\"name\":\"" + name + "\",\"category\":\"" + category + "\",\"location\":\"Çankaya, Ankara\","
				+ "\"roomTypes\":[\"2 + 1\",\"3+1\",\"2+1\"],\"priceMin\":4500000,\"priceMax\":9000000,"
				+ "\"paymentPlan\":\"%30 peşin, 24 ay vade\",\"deliveryDate\":\"2027-06-30\","
				+ "\"highlights\":\"Havuz\\nOtopark\"}";
	}

	private String uploadImage(TestUser user, String projectId, byte[] bytes) throws Exception {
		byte[] padded = Arrays.copyOf(bytes, bytes.length);
		return JsonPath.read(mvc.perform(multipart("/projects/" + projectId + "/images")
			.file(new MockMultipartFile("image", "x.bin", "application/octet-stream", padded))
			.with(xsrf())
			.cookie(user.accessCookie()))
			.andExpect(status().isCreated())
			.andReturn()
			.getResponse()
			.getContentAsString(), "$.id");
	}

	private void customer(TestUser user, String name, String tags) throws Exception {
		mvc.perform(post("/customers").with(xsrf())
			.cookie(user.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"fullName\":\"" + name + "\",\"temperature\":\"WARM\",\"score\":50,\"tags\":" + tags + "}"))
			.andExpect(status().isCreated());
	}

}
