package tr.com.yavuzduran;

import static org.assertj.core.api.Assertions.assertThat;
import static tr.com.yavuzduran.support.Fixtures.xsrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import tr.com.yavuzduran.auth.AuthCookies;
import tr.com.yavuzduran.support.Fixtures;
import tr.com.yavuzduran.support.IntegrationTest;
import tr.com.yavuzduran.user.Role;

@IntegrationTest
class AuthApiTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	Fixtures fixtures;

	@Test
	void bootstrapAdminCanLogInAndSeeTheOffice() throws Exception {
		var response = mvc.perform(post("/auth/login").with(xsrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"ADMIN@test.local\",\"password\":\"admin12345\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.role").value("TENANT_ADMIN"))
			.andExpect(jsonPath("$.officeName").value("Test Ofis"))
			.andReturn()
			.getResponse();
		Cookie access = response.getCookie(AuthCookies.ACCESS);
		Cookie refresh = response.getCookie(AuthCookies.REFRESH);
		assertThat(access.isHttpOnly()).isTrue();
		assertThat(refresh.isHttpOnly()).isTrue();
		assertThat(refresh.getPath()).isEqualTo("/auth");
		assertThat(response.getHeaders("Set-Cookie")).filteredOn(h -> h.startsWith("estate_"))
			.hasSize(2)
			.allMatch(h -> h.contains("SameSite=Lax"));

		mvc.perform(get("/auth/me").cookie(access))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.email").value("admin@test.local"));
	}

	@Test
	void wrongPasswordAndUnknownEmailAreRejected() throws Exception {
		var office = fixtures.office("Auth");
		var agent = fixtures.user(office, Role.AGENT);
		for (String body : new String[] { "{\"email\":\"" + agent.email() + "\",\"password\":\"yanlis-parola\"}",
				"{\"email\":\"nobody@test.local\",\"password\":\"whatever-123\"}" }) {
			mvc.perform(post("/auth/login").with(xsrf()).contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().isUnauthorized());
		}
	}

	@Test
	void requestsWithoutSessionOrCsrfTokenAreRejected() throws Exception {
		var office = fixtures.office("Csrf");
		var admin = fixtures.user(office, Role.TENANT_ADMIN);
		mvc.perform(get("/customers")).andExpect(status().isUnauthorized());
		mvc.perform(get("/customers").cookie(new Cookie(AuthCookies.ACCESS, "garbage")))
			.andExpect(status().isUnauthorized());
		// cookie-authenticated state change without the CSRF header
		mvc.perform(post("/customers").cookie(admin.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"fullName\":\"X\",\"temperature\":\"WARM\",\"score\":10}"))
			.andExpect(status().isForbidden());
		Cookie xsrf = mvc.perform(get("/auth/csrf"))
			.andExpect(status().isNoContent())
			.andReturn()
			.getResponse()
			.getCookie("XSRF-TOKEN");
		assertThat(xsrf.isHttpOnly()).isFalse();
		assertThat(xsrf.getPath()).isEqualTo("/");
		// the real double-submit flow, without the test helper
		mvc.perform(post("/auth/logout").cookie(xsrf).header("X-XSRF-TOKEN", xsrf.getValue()))
			.andExpect(status().isNoContent());
		mvc.perform(post("/auth/logout").cookie(xsrf).header("X-XSRF-TOKEN", "wrong"))
			.andExpect(status().isForbidden());
	}

	@Test
	void refreshTokenRotatesAndReuseRevokesTheSession() throws Exception {
		var office = fixtures.office("Refresh");
		var agent = fixtures.user(office, Role.AGENT);
		Cookie first = mvc.perform(post("/auth/login").with(xsrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"" + agent.email() + "\",\"password\":\"" + Fixtures.PASSWORD + "\"}"))
			.andReturn()
			.getResponse()
			.getCookie(AuthCookies.REFRESH);

		Cookie second = mvc.perform(post("/auth/refresh").with(xsrf()).cookie(first))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getCookie(AuthCookies.REFRESH);
		assertThat(second.getValue()).isNotEqualTo(first.getValue());

		// replaying the rotated token is treated as theft: it fails and kills the newer token too
		mvc.perform(post("/auth/refresh").with(xsrf()).cookie(first)).andExpect(status().isUnauthorized());
		mvc.perform(post("/auth/refresh").with(xsrf()).cookie(second)).andExpect(status().isUnauthorized());
	}

	@Test
	void onlyOfficeAdminManagesUsersAndAgentsCanThenLogIn() throws Exception {
		var office = fixtures.office("Users");
		var admin = fixtures.user(office, Role.TENANT_ADMIN);
		var agent = fixtures.user(office, Role.AGENT);

		mvc.perform(get("/users").cookie(agent.accessCookie())).andExpect(status().isForbidden());

		mvc.perform(post("/users").with(xsrf())
			.cookie(admin.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"Yeni.Danisman@test.local\",\"fullName\":\"Yeni Danışman\",\"role\":\"AGENT\","
					+ "\"password\":\"ilk-parola-1\"}"))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.email").value("yeni.danisman@test.local"));
		mvc.perform(post("/users").with(xsrf())
			.cookie(admin.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"yeni.danisman@test.local\",\"fullName\":\"Kopya\",\"role\":\"AGENT\","
					+ "\"password\":\"ilk-parola-1\"}"))
			.andExpect(status().isConflict());
		mvc.perform(post("/users").with(xsrf())
			.cookie(admin.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"root@test.local\",\"fullName\":\"Root\",\"role\":\"SUPER_ADMIN\","
					+ "\"password\":\"ilk-parola-1\"}"))
			.andExpect(status().isBadRequest());

		mvc.perform(post("/users/" + agent.id() + "/password").with(xsrf())
			.cookie(admin.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"password\":\"yeni-parola-2\"}"))
			.andExpect(status().isNoContent());
		assertThat(fixtures.login(agent.email(), "yeni-parola-2")).isNotNull();
		assertThat(fixtures.login("yeni.danisman@test.local", "ilk-parola-1")).isNotNull();
	}

	@Test
	void adminCannotManageUsersOfAnotherOffice() throws Exception {
		var adminA = fixtures.user(fixtures.office("A"), Role.TENANT_ADMIN);
		var agentB = fixtures.user(fixtures.office("B"), Role.AGENT);
		mvc.perform(post("/users/" + agentB.id() + "/password").with(xsrf())
			.cookie(adminA.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"password\":\"ele-gecir-123\"}"))
			.andExpect(status().isNotFound());
		mvc.perform(put("/users/" + agentB.id()).with(xsrf())
			.cookie(adminA.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"fullName\":\"X\",\"role\":\"TENANT_ADMIN\",\"active\":true}"))
			.andExpect(status().isNotFound());
		mvc.perform(get("/users").cookie(adminA.accessCookie()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[?(@.id == '" + agentB.id() + "')]").isEmpty());
	}


	@Test
	void passwordResetAndDeactivationEndOtherSessions() throws Exception {
		var office = fixtures.office("Sessions");
		var admin = fixtures.user(office, Role.TENANT_ADMIN);
		var agent = fixtures.user(office, Role.AGENT);
		Cookie refresh = mvc.perform(post("/auth/login").with(xsrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"" + agent.email() + "\",\"password\":\"" + Fixtures.PASSWORD + "\"}"))
			.andReturn()
			.getResponse()
			.getCookie(AuthCookies.REFRESH);

		mvc.perform(post("/users/" + agent.id() + "/password").with(xsrf())
			.cookie(admin.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"password\":\"yeni-parola-9\"}"))
			.andExpect(status().isNoContent());
		mvc.perform(post("/auth/refresh").with(xsrf()).cookie(refresh)).andExpect(status().isUnauthorized());

		mvc.perform(put("/users/" + agent.id()).with(xsrf())
			.cookie(admin.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"fullName\":\"Ayrıldı\",\"role\":\"AGENT\",\"active\":false}"))
			.andExpect(status().isOk());
		mvc.perform(post("/auth/login").with(xsrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"" + agent.email() + "\",\"password\":\"yeni-parola-9\"}"))
			.andExpect(status().isUnauthorized());
	}

	@Test
	void officeKeepsAtLeastOneActiveAdmin() throws Exception {
		var office = fixtures.office("LastAdmin");
		var admin = fixtures.user(office, Role.TENANT_ADMIN);
		mvc.perform(put("/users/" + admin.id()).with(xsrf())
			.cookie(admin.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"fullName\":\"Ben\",\"role\":\"AGENT\",\"active\":true}"))
			.andExpect(status().isBadRequest());
	}

	@Test
	void platformOperatorIsInvisibleToOfficeAdmins() throws Exception {
		var office = fixtures.office("Platform");
		var admin = fixtures.user(office, Role.TENANT_ADMIN);
		var operator = fixtures.user(office, Role.SUPER_ADMIN);
		mvc.perform(post("/users/" + operator.id() + "/password").with(xsrf())
			.cookie(admin.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"password\":\"ele-gecir-123\"}"))
			.andExpect(status().isNotFound());
		mvc.perform(put("/users/" + operator.id()).with(xsrf())
			.cookie(admin.accessCookie())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"fullName\":\"X\",\"role\":\"AGENT\",\"active\":false}"))
			.andExpect(status().isNotFound());
		mvc.perform(get("/users").cookie(admin.accessCookie()))
			.andExpect(jsonPath("$[?(@.id == '" + operator.id() + "')]").isEmpty());
	}


	@Test
	void cookiePathsUnderTheRealApiContextPath() throws Exception {
		var response = mvc.perform(get("/api/auth/csrf").contextPath("/api")).andReturn().getResponse();
		assertThat(response.getCookie("XSRF-TOKEN").getPath()).as("SPA pages must be able to read it").isEqualTo("/");
		var login = mvc.perform(post("/api/auth/login").contextPath("/api")
			.with(xsrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"admin@test.local\",\"password\":\"admin12345\"}"))
			.andReturn()
			.getResponse();
		assertThat(login.getCookie(AuthCookies.ACCESS).getPath()).isEqualTo("/api");
		assertThat(login.getCookie(AuthCookies.REFRESH).getPath()).isEqualTo("/api/auth");
		assertThat(login.getCookie("XSRF-TOKEN").getValue()).as("login issues a fresh CSRF token").isNotBlank();
	}


	@Test
	void csrfTokenStaysValidAcrossAuthenticatedRequests() throws Exception {
		var agent = fixtures.user(fixtures.office("Csrf2"), Role.AGENT);
		Cookie xsrf = new Cookie("XSRF-TOKEN", "sabit-token-123");
		for (int i = 0; i < 2; i++) {
			var response = mvc.perform(post("/customers").cookie(agent.accessCookie(), xsrf)
				.header("X-XSRF-TOKEN", "sabit-token-123")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"fullName\":\"Müşteri " + i + "\",\"temperature\":\"WARM\",\"score\":10}"))
				.andExpect(status().isCreated())
				.andReturn()
				.getResponse();
			assertThat(response.getCookie("XSRF-TOKEN")).as("token must not rotate").isNull();
		}
	}

}
