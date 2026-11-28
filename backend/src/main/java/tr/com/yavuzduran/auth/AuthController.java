package tr.com.yavuzduran.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import tr.com.yavuzduran.auth.dto.LoginRequest;
import tr.com.yavuzduran.auth.dto.MeResponse;
import tr.com.yavuzduran.tenant.TenantContext;

@RestController
@RequestMapping("/auth")
class AuthController {

	private final AuthService auth;

	private final AuthCookies cookies;

	private final CsrfTokenRepository csrfTokens;

	AuthController(AuthService auth, AuthCookies cookies, CsrfTokenRepository csrfTokens) {
		this.auth = auth;
		this.cookies = cookies;
		this.csrfTokens = csrfTokens;
	}

	/** A new CSRF token at every change of identity, so a token planted before login is useless after it. */
	private void renewCsrfToken(HttpServletRequest request, HttpServletResponse response) {
		// overwriting the cookie is enough; one Set-Cookie header keeps the browser's view unambiguous
		csrfTokens.saveToken(csrfTokens.generateToken(request), request, response);
	}

	/**
	 * Makes sure the {@code XSRF-TOKEN} cookie is set. The SPA calls it before its first state-changing request and
	 * sends the cookie value back in the {@code X-XSRF-TOKEN} header.
	 */
	@GetMapping("/csrf")
	ResponseEntity<Void> csrf(HttpServletRequest request) {
		if (request.getAttribute(CsrfToken.class.getName()) instanceof CsrfToken token) {
			token.getToken();
		}
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/login")
	ResponseEntity<MeResponse> login(@Valid @RequestBody LoginRequest request, HttpServletRequest httpRequest,
			HttpServletResponse httpResponse) {
		return auth.login(request.email(), request.password())
			.map(issued -> {
				cookies.write(httpRequest, httpResponse, issued.accessToken(), issued.refreshToken());
				renewCsrfToken(httpRequest, httpResponse);
				return ResponseEntity.ok(TenantContext.call(issued.user().tenantId(), () -> auth.me(issued.user())));
			})
			.orElseGet(() -> ResponseEntity.status(HttpStatus.UNAUTHORIZED).build());
	}

	@PostMapping("/refresh")
	ResponseEntity<MeResponse> refresh(HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
		return AuthCookies.read(httpRequest, AuthCookies.REFRESH)
			.flatMap(auth::refresh)
			.map(issued -> {
				cookies.write(httpRequest, httpResponse, issued.accessToken(), issued.refreshToken());
				return ResponseEntity.ok(TenantContext.call(issued.user().tenantId(), () -> auth.me(issued.user())));
			})
			.orElseGet(() -> {
				cookies.clear(httpRequest, httpResponse);
				return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
			});
	}

	@PostMapping("/logout")
	ResponseEntity<Void> logout(HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
		AuthCookies.read(httpRequest, AuthCookies.REFRESH).ifPresent(auth::logout);
		cookies.clear(httpRequest, httpResponse);
		renewCsrfToken(httpRequest, httpResponse);
		return ResponseEntity.noContent().build();
	}

	@GetMapping("/me")
	MeResponse me(@AuthenticationPrincipal CurrentUser user) {
		return auth.me(user);
	}

}
