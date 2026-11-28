package tr.com.yavuzduran.auth;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import tr.com.yavuzduran.tenant.TenantEntity;

/** Server-side record of an issued refresh token, so it can be rotated and revoked. */
@Entity
@Table(name = "refresh_tokens")
class RefreshToken extends TenantEntity {

	@Column(name = "user_id", nullable = false, updatable = false)
	private UUID userId;

	@Column(name = "expires_at", nullable = false, updatable = false)
	private Instant expiresAt;

	@Column(name = "revoked_at")
	private Instant revokedAt;

	protected RefreshToken() {
	}

	RefreshToken(UUID userId, Instant expiresAt) {
		this.userId = userId;
		this.expiresAt = expiresAt;
	}

	UUID getUserId() {
		return userId;
	}

	Instant getExpiresAt() {
		return expiresAt;
	}

	boolean isUsable(Instant now) {
		return revokedAt == null && now.isBefore(expiresAt);
	}

	boolean isRevoked() {
		return revokedAt != null;
	}

	void revoke(Instant now) {
		if (revokedAt == null) {
			revokedAt = now;
		}
	}

}
