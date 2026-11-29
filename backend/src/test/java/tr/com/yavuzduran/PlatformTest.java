package tr.com.yavuzduran;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static tr.com.yavuzduran.support.Fixtures.xsrf;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import tr.com.yavuzduran.common.BadRequestException;
import tr.com.yavuzduran.storage.FileStorage;
import tr.com.yavuzduran.stt.MeteredTranscriber;
import tr.com.yavuzduran.stt.TranscriptionException;
import tr.com.yavuzduran.support.Fixtures;
import tr.com.yavuzduran.support.Fixtures.TestUser;
import tr.com.yavuzduran.support.IntegrationTest;
import tr.com.yavuzduran.tenant.TenantContext;
import tr.com.yavuzduran.user.Role;

/** Platform administration: offices, activation, quotas (#15). */
@IntegrationTest
class PlatformTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	Fixtures fixtures;

	@Autowired
	MeteredTranscriber transcriber;

	@Autowired
	FileStorage storage;

	TestUser operator;

	TestUser officeAdmin;

	TestUser agent;

	@BeforeEach
	void setUp() {
		UUID home = fixtures.office("Kurucu");
		operator = fixtures.user(home, Role.SUPER_ADMIN);
		UUID office = fixtures.office("Müşteri Ofis");
		officeAdmin = fixtures.user(office, Role.TENANT_ADMIN);
		agent = fixtures.user(office, Role.AGENT);
	}

	@Test
	void onlyTheOperatorManagesOffices() throws Exception {
		mvc.perform(get("/platform/offices").cookie(officeAdmin.accessCookie())).andExpect(status().isForbidden());
		mvc.perform(get("/platform/offices").cookie(agent.accessCookie())).andExpect(status().isForbidden());
		mvc.perform(get("/platform/offices/" + officeAdmin.tenantId() + "/users").cookie(officeAdmin.accessCookie()))
			.andExpect(status().isForbidden());
		mvc.perform(post("/platform/offices").with(xsrf())
			.cookie(officeAdmin.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"office\":{\"name\":\"X\",\"active\":true,\"plan\":\"PRO\"},\"adminEmail\":\"x@x.local\","
					+ "\"adminName\":\"X\"}"))
			.andExpect(status().isForbidden());
		mvc.perform(get("/platform/offices").cookie(operator.accessCookie()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[*].name", hasItem("Müşteri Ofis")));
		// the operator administers offices but never works with an office's data or staff directly
		for (String path : new String[] { "/customers", "/users", "/listings", "/tasks/agenda", "/office/usage" }) {
			mvc.perform(get(path).cookie(operator.accessCookie())).andExpect(status().isForbidden());
		}
		// an office's usage is its own
		mvc.perform(get("/office/usage").cookie(officeAdmin.accessCookie()))
			.andExpect(jsonPath("$.id").value(officeAdmin.tenantId().toString()))
			.andExpect(jsonPath("$.name").value("Müşteri Ofis"));
	}

	@Test
	void operatorCreatesAnOfficeWhoseAdminLogsInAndSeesOnlyItsOwnData() throws Exception {
		String email = "yeni-" + UUID.randomUUID() + "@test.local";
		var created = mvc.perform(post("/platform/offices").with(xsrf())
			.cookie(operator.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"office\":{\"name\":\"Yeni Emlak\",\"active\":true,\"plan\":\"TRIAL\",\"maxUsers\":2},"
					+ "\"adminEmail\":\"" + email + "\",\"adminName\":\"Yeni Yönetici\"}"))
			.andExpect(status().isCreated())
			.andReturn().getResponse().getContentAsString();
		String password = JsonPath.read(created, "$.temporaryPassword");
		var cookie = fixtures.login(email, password);
		mvc.perform(get("/customers").cookie(cookie)).andExpect(jsonPath("$.items").isEmpty());
		mvc.perform(get("/office/usage").cookie(cookie))
			.andExpect(jsonPath("$.plan").value("TRIAL"))
			.andExpect(jsonPath("$.maxUsers").value(2))
			.andExpect(jsonPath("$.activeUsers").value(1));

		// user quota: the admin plus one more
		mvc.perform(post("/users").with(xsrf())
			.cookie(cookie)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"a-" + UUID.randomUUID() + "@test.local\",\"fullName\":\"A\",\"role\":\"AGENT\","
					+ "\"password\":\"parola-12345\"}"))
			.andExpect(status().isCreated());
		mvc.perform(post("/users").with(xsrf())
			.cookie(cookie)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"b-" + UUID.randomUUID() + "@test.local\",\"fullName\":\"B\",\"role\":\"AGENT\","
					+ "\"password\":\"parola-12345\"}"))
			.andExpect(status().isBadRequest());
	}

	@Test
	void deactivatedOfficeCannotLogIn() throws Exception {
		UUID office = officeAdmin.tenantId();
		mvc.perform(put("/platform/offices/" + office).with(xsrf())
			.cookie(operator.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"name\":\"Müşteri Ofis\",\"active\":false,\"plan\":\"STANDARD\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.active").value(false));
		assertThatThrownBy(() -> fixtures.login(officeAdmin.email(), Fixtures.PASSWORD))
			.hasMessageContaining("401");
		// tokens issued before closing stop working at once
		mvc.perform(get("/customers").cookie(officeAdmin.accessCookie())).andExpect(status().isUnauthorized());
		// the operator cannot lock themself out
		mvc.perform(put("/platform/offices/" + operator.tenantId()).with(xsrf())
			.cookie(operator.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"name\":\"Kurucu\",\"active\":false,\"plan\":\"STANDARD\"}"))
			.andExpect(status().isBadRequest());

		mvc.perform(put("/platform/offices/" + office).with(xsrf())
			.cookie(operator.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"name\":\"Müşteri Ofis\",\"active\":true,\"plan\":\"STANDARD\"}"))
			.andExpect(status().isOk());
		fixtures.login(officeAdmin.email(), Fixtures.PASSWORD);
	}

	@Test
	void operatorInvitesUsersAndTheOperatorStaysHidden() throws Exception {
		UUID office = officeAdmin.tenantId();
		String email = "davet-" + UUID.randomUUID() + "@test.local";
		var invited = mvc.perform(post("/platform/offices/" + office + "/users").with(xsrf())
			.cookie(operator.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"" + email + "\",\"fullName\":\"Davetli\",\"role\":\"AGENT\"}"))
			.andExpect(status().isCreated())
			.andReturn().getResponse().getContentAsString();
		fixtures.login(email, JsonPath.read(invited, "$.temporaryPassword"));
		mvc.perform(post("/platform/offices/" + office + "/users").with(xsrf())
			.cookie(operator.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"x-" + UUID.randomUUID() + "@test.local\",\"fullName\":\"X\",\"role\":\"SUPER_ADMIN\"}"))
			.andExpect(status().isBadRequest());
		mvc.perform(get("/platform/offices/" + operator.tenantId() + "/users").cookie(operator.accessCookie()))
			.andExpect(jsonPath("$[*].id", not(hasItem(operator.id().toString()))));
		mvc.perform(get("/platform/offices/" + UUID.randomUUID() + "/users").cookie(operator.accessCookie()))
			.andExpect(status().isNotFound());
		mvc.perform(get("/office/usage").cookie(agent.accessCookie())).andExpect(status().isNotFound());
	}

	@Test
	void speechMinutesAndStorageAreLimited() throws Exception {
		UUID office = officeAdmin.tenantId();
		mvc.perform(put("/platform/offices/" + office).with(xsrf())
			.cookie(operator.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"name\":\"Müşteri Ofis\",\"active\":true,\"plan\":\"TRIAL\",\"maxStorageMb\":1,"
					+ "\"maxSttMinutes\":1}"))
			.andExpect(status().isOk());

		var audio = Files.createTempFile("note", ".webm");
		Files.writeString(audio, "merhaba");
		// the fake counts one minute per recording: the first fits, the second is over the quota
		assertThat(TenantContext.call(office, () -> transcriber.transcribe(audio, "audio/webm"))).isEqualTo("merhaba");
		assertThatThrownBy(() -> TenantContext.call(office, () -> transcriber.transcribe(audio, "audio/webm")))
			.isInstanceOf(TranscriptionException.class)
			.hasMessageContaining("quota");
		// another office is not affected
		assertThat(TenantContext.call(operator.tenantId(), () -> transcriber.transcribe(audio, "audio/webm")))
			.isEqualTo("merhaba");

		TenantContext.run(office, () -> storage.save("test", "small.bin", new ByteArrayInputStream(new byte[1000])));
		assertThatThrownBy(() -> TenantContext.run(office,
				() -> storage.save("test", "big.bin", new ByteArrayInputStream(new byte[2 * 1024 * 1024]))))
			.isInstanceOf(BadRequestException.class);
		mvc.perform(get("/office/usage").cookie(officeAdmin.accessCookie()))
			.andExpect(jsonPath("$.sttMinutesThisMonth").value(1))
			.andExpect(jsonPath("$.storageMb").value(1));
	}

}
