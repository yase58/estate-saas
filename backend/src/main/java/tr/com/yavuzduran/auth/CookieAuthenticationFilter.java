package tr.com.yavuzduran.auth;

import java.io.IOException;
import java.util.List;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.web.filter.OncePerRequestFilter;

import tr.com.yavuzduran.tenant.TenantContext;
import tr.com.yavuzduran.tenant.TenantStatus;

/**
 * Authenticates a request from the access-token cookie and binds its tenant for the rest of the request
 * (ADR-0003, ADR-0006). Deliberately not the OAuth2 resource-server DSL: that one disables CSRF for every request
 * carrying a token, which is unsafe when the token travels in a cookie.
 */
class CookieAuthenticationFilter extends OncePerRequestFilter {

	private final TokenService tokens;

	private final TenantStatus offices;

	CookieAuthenticationFilter(TokenService tokens, TenantStatus offices) {
		this.tokens = tokens;
		this.offices = offices;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		CurrentUser user = AuthCookies.read(request, AuthCookies.ACCESS).map(this::verify).orElse(null);
		// a closed office is out at once, whatever its tokens say
		if (user == null || !offices.isActive(user.tenantId())) {
			chain.doFilter(request, response);
			return;
		}
		var authentication = new UsernamePasswordAuthenticationToken(user, null,
				List.of(new SimpleGrantedAuthority("ROLE_" + user.role().name())));
		var context = SecurityContextHolder.createEmptyContext();
		context.setAuthentication(authentication);
		SecurityContextHolder.setContext(context);
		try {
			TenantContext.call(user.tenantId(), () -> {
				chain.doFilter(request, response);
				return null;
			});
		}
		catch (IOException | ServletException | RuntimeException ex) {
			throw ex;
		}
		catch (Exception ex) {
			throw new ServletException(ex);
		}
		finally {
			SecurityContextHolder.clearContext();
		}
	}

	private CurrentUser verify(String token) {
		try {
			return tokens.verifyAccessToken(token);
		}
		catch (JwtException | IllegalArgumentException ex) {
			return null;
		}
	}

}
