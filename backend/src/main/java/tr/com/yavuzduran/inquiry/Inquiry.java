package tr.com.yavuzduran.inquiry;

import java.math.BigDecimal;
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

import tr.com.yavuzduran.listing.DealType;
import tr.com.yavuzduran.listing.PropertyType;
import tr.com.yavuzduran.tenant.TenantEntity;

/** What a customer is looking for (#9). Seen by the customer's agent and the office admin. */
@Entity
@Table(name = "inquiries")
public class Inquiry extends TenantEntity {

	@Column(name = "customer_id", nullable = false)
	private UUID customerId;

	@Column(name = "owner_user_id", nullable = false)
	private UUID ownerUserId;

	@Enumerated(EnumType.STRING)
	@Column(name = "deal_type", nullable = false)
	private DealType dealType;

	@Enumerated(EnumType.STRING)
	@Column(name = "property_type", nullable = false)
	private PropertyType propertyType;

	@Column(name = "province_id")
	private Integer provinceId;

	@JdbcTypeCode(SqlTypes.ARRAY)
	@Column(name = "district_ids", nullable = false, columnDefinition = "int[]")
	private List<Integer> districtIds = new ArrayList<>();

	@JdbcTypeCode(SqlTypes.ARRAY)
	@Column(name = "neighbourhood_ids", nullable = false, columnDefinition = "uuid[]")
	private List<UUID> neighbourhoodIds = new ArrayList<>();

	@Column(name = "area_min")
	private Integer areaMin;

	@Column(name = "area_max")
	private Integer areaMax;

	@JdbcTypeCode(SqlTypes.ARRAY)
	@Column(name = "room_types", nullable = false, columnDefinition = "text[]")
	private List<String> roomTypes = new ArrayList<>();

	@Column(name = "budget_min", precision = 15, scale = 2)
	private BigDecimal budgetMin;

	@Column(name = "budget_max", precision = 15, scale = 2)
	private BigDecimal budgetMax;

	@Column(nullable = false)
	private boolean mortgage;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private tr.com.yavuzduran.common.Visibility visibility = tr.com.yavuzduran.common.Visibility.PRIVATE;

	@Column(name = "trade_in", nullable = false)
	private boolean tradeIn;

	@Column(name = "urgency_note")
	private String urgencyNote;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private InquiryStatus status = InquiryStatus.OPEN;

	@Column(nullable = false)
	private String description = "";

	protected Inquiry() {
	}

	Inquiry(UUID customerId, UUID ownerUserId) {
		this.customerId = customerId;
		this.ownerUserId = ownerUserId;
	}

	public UUID getCustomerId() {
		return customerId;
	}

	public UUID getOwnerUserId() {
		return ownerUserId;
	}

	public DealType getDealType() {
		return dealType;
	}

	public PropertyType getPropertyType() {
		return propertyType;
	}

	public Integer getProvinceId() {
		return provinceId;
	}

	public List<Integer> getDistrictIds() {
		return List.copyOf(districtIds);
	}

	public List<UUID> getNeighbourhoodIds() {
		return List.copyOf(neighbourhoodIds);
	}

	public Integer getAreaMin() {
		return areaMin;
	}

	public Integer getAreaMax() {
		return areaMax;
	}

	public List<String> getRoomTypes() {
		return List.copyOf(roomTypes);
	}

	public BigDecimal getBudgetMin() {
		return budgetMin;
	}

	public BigDecimal getBudgetMax() {
		return budgetMax;
	}

	public boolean isMortgage() {
		return mortgage;
	}

	public boolean isTradeIn() {
		return tradeIn;
	}

	public String getUrgencyNote() {
		return urgencyNote;
	}

	public InquiryStatus getStatus() {
		return status;
	}

	public String getDescription() {
		return description;
	}

	void moveToCustomer(UUID customerId, UUID ownerUserId) {
		this.customerId = customerId;
		this.ownerUserId = ownerUserId;
	}

	void assignTo(UUID ownerUserId) {
		this.ownerUserId = ownerUserId;
	}

	void update(DealType dealType, PropertyType propertyType, Integer provinceId, List<Integer> districtIds,
			List<UUID> neighbourhoodIds, Integer areaMin, Integer areaMax, List<String> roomTypes,
			BigDecimal budgetMin, BigDecimal budgetMax, boolean mortgage, boolean tradeIn, String urgencyNote,
			InquiryStatus status) {
		this.dealType = dealType;
		this.propertyType = propertyType;
		this.provinceId = provinceId;
		this.districtIds = new ArrayList<>(districtIds);
		this.neighbourhoodIds = new ArrayList<>(neighbourhoodIds);
		this.areaMin = areaMin;
		this.areaMax = areaMax;
		this.roomTypes = new ArrayList<>(roomTypes);
		this.budgetMin = budgetMin;
		this.budgetMax = budgetMax;
		this.mortgage = mortgage;
		this.tradeIn = tradeIn;
		this.urgencyNote = urgencyNote;
		this.status = status;
	}

	void replaceDescription(String description) {
		this.description = description == null ? "" : description;
	}

	void appendBlock(String block) {
		description = description.isBlank() ? block : description.stripTrailing() + "\n\n" + block;
	}

	public tr.com.yavuzduran.common.Visibility getVisibility() {
		return visibility;
	}

	void changeVisibility(tr.com.yavuzduran.common.Visibility visibility) {
		this.visibility = visibility == null ? tr.com.yavuzduran.common.Visibility.PRIVATE : visibility;
	}

}
