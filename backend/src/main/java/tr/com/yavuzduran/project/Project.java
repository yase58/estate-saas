package tr.com.yavuzduran.project;

import java.math.BigDecimal;
import java.time.LocalDate;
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

/** A construction/housing project the office sells (e.g. "Cuse 1070"). Visible to the whole office. */
@Entity
@Table(name = "projects")
public class Project extends TenantEntity {

	@Column(nullable = false)
	private String name;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private ProjectCategory category = ProjectCategory.RESIDENTIAL;

	private String location;

	@JdbcTypeCode(SqlTypes.ARRAY)
	@Column(name = "room_types", nullable = false, columnDefinition = "text[]")
	private List<String> roomTypes = new ArrayList<>();

	@Column(name = "price_min", precision = 15, scale = 2)
	private BigDecimal priceMin;

	@Column(name = "price_max", precision = 15, scale = 2)
	private BigDecimal priceMax;

	@Column(name = "payment_plan")
	private String paymentPlan;

	@Column(name = "delivery_date")
	private LocalDate deliveryDate;

	private String highlights;

	@Column(nullable = false)
	private String description = "";

	@Column(name = "created_by", nullable = false, updatable = false)
	private UUID createdBy;

	protected Project() {
	}

	public Project(UUID createdBy, String name) {
		this.createdBy = createdBy;
		this.name = name;
	}

	public String getName() {
		return name;
	}

	public ProjectCategory getCategory() {
		return category;
	}

	public String getLocation() {
		return location;
	}

	public List<String> getRoomTypes() {
		return List.copyOf(roomTypes);
	}

	public BigDecimal getPriceMin() {
		return priceMin;
	}

	public BigDecimal getPriceMax() {
		return priceMax;
	}

	public String getPaymentPlan() {
		return paymentPlan;
	}

	public LocalDate getDeliveryDate() {
		return deliveryDate;
	}

	public String getHighlights() {
		return highlights;
	}

	public String getDescription() {
		return description;
	}

	public UUID getCreatedBy() {
		return createdBy;
	}

	public void updateDetails(String name, ProjectCategory category, String location, List<String> roomTypes,
			BigDecimal priceMin, BigDecimal priceMax, String paymentPlan, LocalDate deliveryDate, String highlights) {
		if (priceMin != null && priceMax != null && priceMin.compareTo(priceMax) > 0) {
			throw new BadRequestException("En düşük fiyat en yüksek fiyattan büyük olamaz");
		}
		this.name = name;
		this.category = category;
		this.location = location;
		this.roomTypes = new ArrayList<>(roomTypes);
		this.priceMin = priceMin;
		this.priceMax = priceMax;
		this.paymentPlan = paymentPlan;
		this.deliveryDate = deliveryDate;
		this.highlights = highlights;
	}

	/** Appends a labelled block; existing text is never changed (CLAUDE.md rule 5). */
	public void appendBlock(String block) {
		description = description.isBlank() ? block : description.stripTrailing() + "\n\n" + block;
	}

	public void replaceDescription(String description) {
		this.description = description == null ? "" : description;
	}

}
