package tr.com.yavuzduran.auth;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.authorization.AuthenticatedAuthorizationManager;
import org.springframework.security.authorization.AuthorityAuthorizationManager;
import org.springframework.security.authorization.AuthorizationManagers;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.session.NullAuthenticatedSessionStrategy;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;

import tr.com.yavuzduran.tenant.TenantStatus;

@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
class SecurityConfig {

	/**
	 * Double-submit cookie: the SPA reads XSRF-TOKEN (path "/" so every page sees it) and echoes it in
	 * X-XSRF-TOKEN on state-changing requests. Login and logout replace it (AuthController).
	 */
	@Bean
	CookieCsrfTokenRepository csrfTokenRepository() {
		var csrfTokens = CookieCsrfTokenRepository.withHttpOnlyFalse();
		csrfTokens.setCookiePath("/");
		csrfTokens.setCookieCustomizer(c -> c.sameSite("Lax"));
		return csrfTokens;
	}

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http, TokenService tokens, TenantStatus offices,
			CookieCsrfTokenRepository csrfTokens) {
		// spa() installs its own repository, so ours must be set after it
		// No token rotation: every cookie-authenticated request looks like a new login to the session-management
		// filter, so rotating would invalidate the token of concurrent requests from the SPA.
		http.csrf(csrf -> csrf.spa()
			.csrfTokenRepository(csrfTokens)
			.sessionAuthenticationStrategy(new NullAuthenticatedSessionStrategy())
			// Meta calls the webhook server to server; its signature is checked instead (WhatsAppWebhookController)
			.ignoringRequestMatchers("/whatsapp/webhook/**"))
			.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			.httpBasic(b -> b.disable())
			.formLogin(f -> f.disable())
			.logout(l -> l.disable())
			.requestCache(c -> c.disable())
			.authorizeHttpRequests(auth -> auth
				.requestMatchers("/auth/csrf", "/auth/login", "/auth/refresh", "/auth/logout").permitAll()
				.requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info").permitAll()
				.requestMatchers("/v3/api-docs", "/v3/api-docs/**").permitAll()
				.requestMatchers("/error").permitAll()
				// called by calendar apps and Meta without a login: a secret link / a signed request (#25, #26)
				.requestMatchers("/calendar/ics/**", "/whatsapp/webhook/**").permitAll()
				.requestMatchers("/auth/**").authenticated()
				.requestMatchers("/platform/**").hasRole("SUPER_ADMIN")
				// the platform operator administers offices; it never works with an office's business data
				.anyRequest()
				.access(AuthorizationManagers.allOf(AuthenticatedAuthorizationManager.authenticated(),
						AuthorizationManagers.not(AuthorityAuthorizationManager.hasRole("SUPER_ADMIN")))))
			.exceptionHandling(e -> e.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
			.addFilterBefore(new CookieAuthenticationFilter(tokens, offices), UsernamePasswordAuthenticationFilter.class);
		return http.build();
	}

	/** bcrypt by default; the delegating encoder keeps hashes upgradable ({@code {bcrypt}...}). */
	@Bean
	PasswordEncoder passwordEncoder() {
		return PasswordEncoderFactories.createDelegatingPasswordEncoder();
	}

}
