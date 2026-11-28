package tr.com.yavuzduran.interaction;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import tr.com.yavuzduran.tenant.TenantEntity;

/** One entry of a customer's chronological history. */
@Entity
@Table(name = "interactions")
public class Interaction extends TenantEntity {

	@Column(name = "customer_id", nullable = false, updatable = false)
	private UUID customerId;

	@Column(name = "author_user_id", nullable = false, updatable = false)
	private UUID authorUserId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false)
	private InteractionSource source;

	@Column(nullable = false)
	private String body;

	@Column(name = "occurred_at", nullable = false)
	private Instant occurredAt;

	protected Interaction() {
	}

	public Interaction(UUID customerId, UUID authorUserId, InteractionSource source, String body, Instant occurredAt) {
		this.customerId = customerId;
		this.authorUserId = authorUserId;
		this.source = source;
		this.body = body;
		this.occurredAt = occurredAt;
	}

	public UUID getCustomerId() {
		return customerId;
	}

	public UUID getAuthorUserId() {
		return authorUserId;
	}

	public InteractionSource getSource() {
		return source;
	}

	public String getBody() {
		return body;
	}

	public Instant getOccurredAt() {
		return occurredAt;
	}

	public void correct(String body) {
		this.body = body;
	}

}
