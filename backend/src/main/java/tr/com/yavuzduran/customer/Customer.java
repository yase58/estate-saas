package tr.com.yavuzduran.customer;

import java.math.BigDecimal;
import java.time.Instant;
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

import tr.com.yavuzduran.common.BadRequestException;
import tr.com.yavuzduran.tenant.TenantEntity;

@Entity
@Table(name = "customers")
public class Customer extends TenantEntity {

	@Column(name = "owner_user_id", nullable = false)
	private UUID ownerUserId;

	@Column(name = "full_name", nullable = false)
	private String fullName;

	private String phone;

	private String email;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private Temperature temperature = Temperature.WARM;

	@Column(nullable = false)
	private short score = 50;

	@Column(name = "budget_min", precision = 15, scale = 2)
	private BigDecimal budgetMin;

	@Column(name = "budget_max", precision = 15, scale = 2)
	private BigDecimal budgetMax;

	@Column(name = "budget_note")
	private String budgetNote;

	@Column(nullable = false)
	private String description = "";

	@Column(name = "last_contact_at")
	private Instant lastContactAt;

	@JdbcTypeCode(SqlTypes.ARRAY)
	@Column(nullable = false, columnDefinition = "text[]")
	private List<String> tags = new ArrayList<>();

	private String source;

	protected Customer() {
	}

	public Customer(UUID ownerUserId, String fullName) {
		this.ownerUserId = ownerUserId;
		this.fullName = fullName;
	}

	public UUID getOwnerUserId() {
		return ownerUserId;
	}

	public String getFullName() {
		return fullName;
	}

	public String getPhone() {
		return phone;
	}

	public String getEmail() {
		return email;
	}

	public Temperature getTemperature() {
		return temperature;
	}

	public int getScore() {
		return score;
	}

	public BigDecimal getBudgetMin() {
		return budgetMin;
	}

	public BigDecimal getBudgetMax() {
		return budgetMax;
	}

	public String getBudgetNote() {
		return budgetNote;
	}

	public String getDescription() {
		return description;
	}

	public Instant getLastContactAt() {
		return lastContactAt;
	}

	public String getSource() {
		return source;
	}

	public void changeSource(String source) {
		this.source = source == null || source.isBlank() ? null : source.trim();
	}

	/** Fills the e-mail only when none is set (imports never overwrite what the agent entered). */
	public void fillEmail(String email) {
		if (this.email == null && email != null && !email.isBlank()) {
			this.email = email.trim();
		}
	}

	public List<String> getTags() {
		return List.copyOf(tags);
	}

	public void replaceTags(List<String> tags) {
		this.tags = new ArrayList<>(tags);
	}

	public void replaceDescription(String description) {
		this.description = description == null ? "" : description;
	}

	/** Records a contact; never moves the date backwards. */
	public void touchContact(Instant at) {
		if (lastContactAt == null || at.isAfter(lastContactAt)) {
			lastContactAt = at;
		}
	}

	public void assignTo(UUID ownerUserId) {
		this.ownerUserId = ownerUserId;
	}

	public void updateDetails(String fullName, String phone, String email, Temperature temperature, int score,
			BigDecimal budgetMin, BigDecimal budgetMax, String budgetNote, String description) {
		if (budgetMin != null && budgetMax != null && budgetMin.compareTo(budgetMax) > 0) {
			throw new BadRequestException("En düşük bütçe en yüksek bütçeden büyük olamaz");
		}
		this.fullName = fullName;
		this.phone = phone;
		this.email = email;
		this.temperature = temperature;
		this.score = (short) score;
		this.budgetMin = budgetMin;
		this.budgetMax = budgetMax;
		this.budgetNote = budgetNote;
		this.description = description == null ? "" : description;
	}

}
