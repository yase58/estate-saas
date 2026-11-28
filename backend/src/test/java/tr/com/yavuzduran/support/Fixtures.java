package tr.com.yavuzduran.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.Arrays;
import java.util.UUID;

import jakarta.servlet.http.Cookie;

import org.springframework.boot.test.context.TestComponent;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.support.TransactionTemplate;

import tr.com.yavuzduran.auth.AuthCookies;
import tr.com.yavuzduran.tenant.TenantContext;
import tr.com.yavuzduran.tenant.TenantService;
import tr.com.yavuzduran.user.Role;
import tr.com.yavuzduran.user.UserService;

/** Creates offices and users directly through the services and logs them in through the real API. */
@TestComponent
public class Fixtures {

	public static final String PASSWORD = "parola-12345";

	private final TenantService tenants;

	private final UserService users;

	private final TransactionTemplate tx;

	private final MockMvc mvc;

	private final JdbcTemplate jdbc;

	Fixtures(TenantService tenants, UserService users, TransactionTemplate tx, MockMvc mvc, JdbcTemplate jdbc) {
		this.jdbc = jdbc;
		this.tenants = tenants;
		this.users = users;
		this.tx = tx;
		this.mvc = mvc;
	}

	public UUID office(String name) {
		UUID id = TenantService.newTenantId();
		TenantContext.run(id, () -> tx.executeWithoutResult(s -> tenants.create(id, name)));
		return id;
	}

	public TestUser user(UUID tenantId, Role role) {
		String email = role.name().toLowerCase() + "-" + UUID.randomUUID() + "@test.local";
		// the API never creates platform operators, so promote a regular user directly in the database
		Role created = role == Role.SUPER_ADMIN ? Role.AGENT : role;
		UUID id = TenantContext.call(tenantId,
				() -> users.create(email, "Test " + role.name(), created, PASSWORD).getId());
		if (role == Role.SUPER_ADMIN) {
			TenantContext.run(tenantId, () -> jdbc.update("update users set role = 'SUPER_ADMIN' where id = ?", id));
		}
		return new TestUser(id, tenantId, email, login(email, PASSWORD));
	}

	/**
	 * The real double-submit CSRF flow: the same random value as {@code XSRF-TOKEN} cookie and
	 * {@code X-XSRF-TOKEN} header. (Spring's {@code csrf()} test helper swaps the token repository of the shared
	 * filter for a session-based one, which would hide misconfiguration.)
	 */
	public static RequestPostProcessor xsrf() {
		return request -> {
			String token = UUID.randomUUID().toString();
			Cookie[] existing = request.getCookies() == null ? new Cookie[0] : request.getCookies();
			Cookie[] cookies = Arrays.copyOf(existing, existing.length + 1);
			cookies[existing.length] = new Cookie("XSRF-TOKEN", token);
			request.setCookies(cookies);
			request.addHeader("X-XSRF-TOKEN", token);
			return request;
		};
	}

	public Cookie login(String email, String password) {
		try {
			var response = mvc
				.perform(post("/auth/login").with(xsrf())
					.contentType(MediaType.APPLICATION_JSON)
					.content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
				.andReturn()
				.getResponse();
			if (response.getStatus() != 200) {
				throw new IllegalStateException("login failed: " + response.getStatus());
			}
			return response.getCookie(AuthCookies.ACCESS);
		}
		catch (Exception ex) {
			throw new IllegalStateException(ex);
		}
	}

	public record TestUser(UUID id, UUID tenantId, String email, Cookie accessCookie) {
	}

}
