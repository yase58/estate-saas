package tr.com.yavuzduran.whatsapp;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import tr.com.yavuzduran.tenant.TenantEntity;

/** A user's WhatsApp Business number connected through the Cloud API (#25). Credentials are stored sealed. */
@Entity
@Table(name = "whatsapp_connections")
class WhatsAppConnection extends TenantEntity {

	@Column(name = "user_id", nullable = false, updatable = false)
	private UUID userId;

	@Column(name = "phone_number_id", nullable = false)
	private String phoneNumberId;

	@Column(name = "display_phone")
	private String displayPhone;

	@Column(name = "access_token_sealed", nullable = false)
	private String accessTokenSealed;

	@Column(name = "app_secret_sealed", nullable = false)
	private String appSecretSealed;

	@Column(name = "verify_token", nullable = false)
	private String verifyToken;

	@Column(name = "last_event_at")
	private Instant lastEventAt;

	@Column(name = "last_error")
	private String lastError;

	protected WhatsAppConnection() {
	}

	WhatsAppConnection(UUID userId, String verifyToken) {
		this.userId = userId;
		this.verifyToken = verifyToken;
	}

	void configure(String phoneNumberId, String displayPhone, String accessTokenSealed, String appSecretSealed) {
		this.phoneNumberId = phoneNumberId;
		this.displayPhone = displayPhone;
		this.accessTokenSealed = accessTokenSealed;
		this.appSecretSealed = appSecretSealed;
		this.lastError = null;
	}

	void received(Instant at) {
		this.lastEventAt = at;
	}

	void failed(String error) {
		this.lastError = error == null ? null : error.substring(0, Math.min(error.length(), 500));
	}

	UUID getUserId() {
		return userId;
	}

	String getPhoneNumberId() {
		return phoneNumberId;
	}

	String getDisplayPhone() {
		return displayPhone;
	}

	String getAccessTokenSealed() {
		return accessTokenSealed;
	}

	String getAppSecretSealed() {
		return appSecretSealed;
	}

	String getVerifyToken() {
		return verifyToken;
	}

	Instant getLastEventAt() {
		return lastEventAt;
	}

	String getLastError() {
		return lastError;
	}

}
