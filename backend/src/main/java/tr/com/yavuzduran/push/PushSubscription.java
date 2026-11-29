package tr.com.yavuzduran.push;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import tr.com.yavuzduran.tenant.TenantEntity;

/** One browser of a user that receives push notifications (#18). */
@Entity
@Table(name = "push_subscriptions")
public class PushSubscription extends TenantEntity {

	@Column(name = "user_id", nullable = false, updatable = false)
	private UUID userId;

	@Column(nullable = false, updatable = false)
	private String endpoint;

	@Column(nullable = false)
	private String p256dh;

	@Column(nullable = false)
	private String auth;

	protected PushSubscription() {
	}

	PushSubscription(UUID userId, String endpoint, String p256dh, String auth) {
		this.userId = userId;
		this.endpoint = endpoint;
		this.p256dh = p256dh;
		this.auth = auth;
	}

	UUID getUserId() {
		return userId;
	}

	String getEndpoint() {
		return endpoint;
	}

	String getP256dh() {
		return p256dh;
	}

	String getAuth() {
		return auth;
	}

	void renew(UUID userId, String p256dh, String auth) {
		this.userId = userId;
		this.p256dh = p256dh;
		this.auth = auth;
	}

}
