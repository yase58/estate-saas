package tr.com.yavuzduran.matching;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import tr.com.yavuzduran.tenant.TenantEntity;

/** One of this office's inquiries matching another office's pooled listing (#16). */
@Entity
@Table(name = "pool_matches")
public class PoolMatch extends TenantEntity {

	@Column(name = "inquiry_id", nullable = false, updatable = false)
	private UUID inquiryId;

	@Column(name = "listing_id", nullable = false, updatable = false)
	private UUID listingId;

	@Column(name = "listing_tenant_id", nullable = false, updatable = false)
	private UUID listingTenantId;

	@Column(nullable = false)
	private short score;

	@JdbcTypeCode(SqlTypes.ARRAY)
	@Column(nullable = false, columnDefinition = "text[]")
	private List<String> reasons = new ArrayList<>();

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private MatchStatus status = MatchStatus.NEW;

	@Column(nullable = false)
	private boolean active = true;

	protected PoolMatch() {
	}

	PoolMatch(UUID inquiryId, UUID listingId, UUID listingTenantId) {
		this.inquiryId = inquiryId;
		this.listingId = listingId;
		this.listingTenantId = listingTenantId;
	}

	public UUID getInquiryId() {
		return inquiryId;
	}

	public UUID getListingId() {
		return listingId;
	}

	public int getScore() {
		return score;
	}

	public List<String> getReasons() {
		return List.copyOf(reasons);
	}

	public MatchStatus getStatus() {
		return status;
	}

	public boolean isActive() {
		return active;
	}

	void rescore(int score, List<String> reasons) {
		this.score = (short) score;
		this.reasons = new ArrayList<>(reasons);
		this.active = true;
	}

	void deactivate() {
		this.active = false;
	}

	void changeStatus(MatchStatus status) {
		this.status = status;
	}

}
