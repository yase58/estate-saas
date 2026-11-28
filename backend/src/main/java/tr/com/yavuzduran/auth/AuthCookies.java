package tr.com.yavuzduran.auth;

import java.time.Duration;
import java.util.Arrays;
import java.util.Optional;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import tr.com.yavuzduran.common.AppProperties;

/** The two {@code httpOnly} auth cookies. The refresh cookie is only sent to {@code /api/auth}. */
@Component
public class AuthCookies {

	public static final String ACCESS = "estate_at";

	public static final String REFRESH = "estate_rt";

	private final AppProperties.Auth settings;

	AuthCookies(AppProperties properties) {
		this.settings = properties.auth();
	}

	public void write(HttpServletRequest request, HttpServletResponse response, String accessToken,
			String refreshToken) {
		add(response, cookie(ACCESS, accessToken, accessPath(request), settings.accessTokenTtl()));
		add(response, cookie(REFRESH, refreshToken, refreshPath(request), settings.refreshTokenTtl()));
	}

	public void clear(HttpServletRequest request, HttpServletResponse response) {
		add(response, cookie(ACCESS, "", accessPath(request), Duration.ZERO));
		add(response, cookie(REFRESH, "", refreshPath(request), Duration.ZERO));
	}

	public static Optional<String> read(HttpServletRequest request, String name) {
		Cookie[] cookies = request.getCookies();
		if (cookies == null) {
			return Optional.empty();
		}
		return Arrays.stream(cookies)
			.filter(c -> name.equals(c.getName()) && c.getValue() != null && !c.getValue().isBlank())
			.map(Cookie::getValue)
			.findFirst();
	}

	private ResponseCookie cookie(String name, String value, String path, Duration maxAge) {
		return ResponseCookie.from(name, value)
			.httpOnly(true)
			.secure(settings.cookieSecure())
			.sameSite("Lax")
			.path(path)
			.maxAge(maxAge)
			.build();
	}

	/** {@code /api}: every API request. */
	private static String accessPath(HttpServletRequest request) {
		String contextPath = request.getContextPath();
		return contextPath == null || contextPath.isEmpty() ? "/" : contextPath;
	}

	/** {@code /api/auth}: only refresh/logout ever receive the long-lived token. */
	private static String refreshPath(HttpServletRequest request) {
		String contextPath = request.getContextPath();
		return (contextPath == null ? "" : contextPath) + "/auth";
	}

	private static void add(HttpServletResponse response, ResponseCookie cookie) {
		response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
	}

}
