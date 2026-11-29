package tr.com.yavuzduran.auth;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import tr.com.yavuzduran.auth.dto.MeResponse;
import tr.com.yavuzduran.tenant.TenantContext;
import tr.com.yavuzduran.tenant.TenantService;
import tr.com.yavuzduran.user.User;
import tr.com.yavuzduran.user.UserService;
import tr.com.yavuzduran.user.UserSessionsInvalidated;
import tr.com.yavuzduran.common.NotFoundException;

@Service
public class AuthService {

	/** Hash of a random string; checked when the email is unknown so both paths take the same time. */
	private final String dummyHash;

	private final JdbcTemplate jdbc;

	private final UserService users;

	private final TenantService tenants;

	private final TokenService tokens;

	private final RefreshTokenRepository refreshTokens;

	private final TransactionTemplate tx;

	AuthService(JdbcTemplate jdbc, UserService users, TenantService tenants, TokenService tokens,
			RefreshTokenRepository refreshTokens, TransactionTemplate tx) {
		this.jdbc = jdbc;
		this.users = users;
		this.tenants = tenants;
		this.tokens = tokens;
		this.refreshTokens = refreshTokens;
		this.tx = tx;
		this.dummyHash = users.hashPassword(UUID.randomUUID().toString());
	}

	/** @return issued tokens, or empty when the email/password pair is wrong or the user is inactive */
	public Optional<IssuedTokens> login(String email, String password) {
		var login = jdbc.query("select user_id, tenant_id, password_hash, active from auth_find_login(?)",
				(rs, i) -> new LoginRow(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class), rs.getString(3),
						rs.getBoolean(4)),
				User.normalizeEmail(email))
			.stream()
			.findFirst();
		if (login.isEmpty()) {
			users.passwordMatches(password, dummyHash);
			return Optional.empty();
		}
		LoginRow row = login.get();
		if (!users.passwordMatches(password, row.passwordHash()) || !row.active()) {
			return Optional.empty();
		}
		return Optional.of(TenantContext.call(row.tenantId(), () -> tx.execute(s -> issue(users.findForAuth(row.userId()).orElseThrow()))));
	}

	/** Rotates a refresh token. Reusing an already rotated token revokes every session of that user. */
	public Optional<IssuedTokens> refresh(String refreshToken) {
		TokenService.RefreshClaims claims;
		try {
			claims = tokens.verifyRefreshToken(refreshToken);
		}
		catch (JwtException | IllegalArgumentException ex) {
			return Optional.empty();
		}
		return TenantContext.call(claims.tenantId(), () -> tx.execute(s -> {
			Instant now = Instant.now();
			var stored = refreshTokens.findById(claims.tokenId()).orElse(null);
			if (stored == null || !stored.getUserId().equals(claims.userId()) || !now.isBefore(stored.getExpiresAt())) {
				return Optional.<IssuedTokens>empty();
			}
			// atomic, so two concurrent uses of one token cannot both succeed
			if (refreshTokens.revokeIfActive(stored.getId(), now) == 0) {
				refreshTokens.revokeAllOfUser(stored.getUserId(), now);
				return Optional.<IssuedTokens>empty();
			}
			if (!tenants.current().isActive()) {
				return Optional.<IssuedTokens>empty();
			}
			var user = users.findForAuth(stored.getUserId()).filter(User::isActive);
			if (user.isEmpty()) {
				return Optional.<IssuedTokens>empty();
			}
			return Optional.of(issue(user.get()));
		}));
	}

	/** Ends every session of the current office (deactivated by the platform operator). */
	@org.springframework.transaction.annotation.Transactional
	public void revokeAllSessionsOfCurrentOffice() {
		refreshTokens.revokeAll(Instant.now());
	}

	/** Ends all sessions of a user whose password, role or active flag changed. */
	@EventListener
	void onSessionsInvalidated(UserSessionsInvalidated event) {
		refreshTokens.revokeAllOfUser(event.userId(), Instant.now());
	}

	public void logout(String refreshToken) {
		try {
			var claims = tokens.verifyRefreshToken(refreshToken);
			TenantContext.run(claims.tenantId(), () -> tx.executeWithoutResult(
					s -> refreshTokens.findById(claims.tokenId()).ifPresent(t -> t.revoke(Instant.now()))));
		}
		catch (JwtException | IllegalArgumentException ex) {
			// nothing to revoke
		}
	}

	public MeResponse me(CurrentUser current) {
		User user = users.findForAuth(current.userId()).orElseThrow(() -> new NotFoundException("Kullanıcı bulunamadı"));
		var office = tenants.current();
		return new MeResponse(user.getId(), user.getEmail(), user.getFullName(), user.getRole(), office.getId(),
				office.getName());
	}

	private IssuedTokens issue(User user) {
		var current = new CurrentUser(user.getId(), user.getTenantId(), user.getRole());
		Instant expiresAt = Instant.now().plus(tokens.settings().refreshTokenTtl());
		var stored = refreshTokens.save(new RefreshToken(user.getId(), expiresAt));
		return new IssuedTokens(current, tokens.accessToken(current),
				tokens.refreshToken(stored.getId(), user.getId(), user.getTenantId(), expiresAt));
	}

	private record LoginRow(UUID userId, UUID tenantId, String passwordHash, boolean active) {
	}

	public record IssuedTokens(CurrentUser user, String accessToken, String refreshToken) {
	}

}
