package tr.com.yavuzduran.calendar;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import tr.com.yavuzduran.tenant.TenantEntity;

/** A user's private calendar subscription link (#26). */
@Entity
@Table(name = "calendar_feeds")
class CalendarFeed extends TenantEntity {

	@Column(name = "user_id", nullable = false, updatable = false)
	private UUID userId;

	@Column(name = "token_hash", nullable = false)
	private byte[] tokenHash;

	@Column(name = "token_sealed", nullable = false)
	private String tokenSealed;

	protected CalendarFeed() {
	}

	CalendarFeed(UUID userId, byte[] tokenHash, String tokenSealed) {
		this.userId = userId;
		this.tokenHash = tokenHash;
		this.tokenSealed = tokenSealed;
	}

	void replaceToken(byte[] tokenHash, String tokenSealed) {
		this.tokenHash = tokenHash;
		this.tokenSealed = tokenSealed;
	}

	UUID getUserId() {
		return userId;
	}

	String getTokenSealed() {
		return tokenSealed;
	}

}
