package tr.com.yavuzduran.auth;

import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import com.nimbusds.jose.jwk.source.ImmutableSecret;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Component;

import tr.com.yavuzduran.common.AppProperties;
import tr.com.yavuzduran.user.Role;

/** Issues and verifies the self-signed (HS256) access and refresh tokens. */
@Component
public class TokenService {

	static final String CLAIM_TENANT = "tenant_id";

	static final String CLAIM_ROLE = "role";

	static final String CLAIM_TYPE = "typ";

	private final JwtEncoder encoder;

	private final JwtDecoder decoder;

	private final AppProperties.Auth settings;

	TokenService(AppProperties properties) {
		this.settings = properties.auth();
		if (settings.jwtSecret() == null || settings.jwtSecret().isBlank()) {
			throw new IllegalStateException("app.auth.jwt-secret (APP_JWT_SECRET) must be set");
		}
		byte[] secret = Base64.getDecoder().decode(settings.jwtSecret().trim());
		if (secret.length < 32) {
			throw new IllegalStateException("app.auth.jwt-secret must be at least 256 bits (openssl rand -base64 32)");
		}
		SecretKey key = new SecretKeySpec(secret, "HmacSHA256");
		this.encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
		this.decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
	}

	public String accessToken(CurrentUser user) {
		Instant now = Instant.now();
		var claims = JwtClaimsSet.builder()
			.subject(user.userId().toString())
			.claim(CLAIM_TENANT, user.tenantId().toString())
			.claim(CLAIM_ROLE, user.role().name())
			.claim(CLAIM_TYPE, "access")
			.issuedAt(now)
			.expiresAt(now.plus(settings.accessTokenTtl()))
			.build();
		return encode(claims);
	}

	public String refreshToken(UUID tokenId, UUID userId, UUID tenantId, Instant expiresAt) {
		var claims = JwtClaimsSet.builder()
			.id(tokenId.toString())
			.subject(userId.toString())
			.claim(CLAIM_TENANT, tenantId.toString())
			.claim(CLAIM_TYPE, "refresh")
			.issuedAt(Instant.now())
			.expiresAt(expiresAt)
			.build();
		return encode(claims);
	}

	/** @return the user of a valid access token; throws {@code JwtException} otherwise */
	public CurrentUser verifyAccessToken(String token) {
		Jwt jwt = decode(token, "access");
		return new CurrentUser(UUID.fromString(jwt.getSubject()), UUID.fromString(jwt.getClaimAsString(CLAIM_TENANT)),
				Role.valueOf(jwt.getClaimAsString(CLAIM_ROLE)));
	}

	public RefreshClaims verifyRefreshToken(String token) {
		Jwt jwt = decode(token, "refresh");
		return new RefreshClaims(UUID.fromString(jwt.getId()), UUID.fromString(jwt.getSubject()),
				UUID.fromString(jwt.getClaimAsString(CLAIM_TENANT)));
	}

	public AppProperties.Auth settings() {
		return settings;
	}

	private Jwt decode(String token, String expectedType) {
		Jwt jwt = decoder.decode(token);
		if (!expectedType.equals(jwt.getClaimAsString(CLAIM_TYPE))) {
			throw new org.springframework.security.oauth2.jwt.BadJwtException("Unexpected token type");
		}
		return jwt;
	}

	private String encode(JwtClaimsSet claims) {
		var header = JwsHeader.with(MacAlgorithm.HS256).build();
		return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
	}

	public record RefreshClaims(UUID tokenId, UUID userId, UUID tenantId) {
	}

}
