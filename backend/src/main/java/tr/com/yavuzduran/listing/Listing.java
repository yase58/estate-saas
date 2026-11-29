package tr.com.yavuzduran.listing;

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

import tr.com.yavuzduran.tenant.TenantEntity;

/** A property the office markets (#9). Visible to the whole office; edited by its agent or the office admin. */
@Entity
@Table(name = "listings")
public class Listing extends TenantEntity {

	@Column(name = "owner_user_id", nullable = false)
	private UUID ownerUserId;

	@Enumerated(EnumType.STRING)
	@Column(name = "deal_type", nullable = false)
	private DealType dealType;

	@Enumerated(EnumType.STRING)
	@Column(name = "property_type", nullable = false)
	private PropertyType propertyType;

	@Column(nullable = false)
	private String title;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private ListingStatus status = ListingStatus.ACTIVE;

	@Column(name = "contact_name")
	private String contactName;

	@Column(name = "contact_phone")
	private String contactPhone;

	private String source;

	@Column(name = "province_id")
	private Integer provinceId;

	@Column(name = "district_id")
	private Integer districtId;

	@Column(name = "neighbourhood_id")
	private UUID neighbourhoodId;

	private String address;

	@Column(precision = 15, scale = 2)
	private BigDecimal price;

	@Column(name = "area_gross")
	private Integer areaGross;

	@Column(name = "area_net")
	private Integer areaNet;

	@Column(name = "room_type")
	private String roomType;

	private String floor;

	@Column(name = "building_age")
	private Short buildingAge;

	@Enumerated(EnumType.STRING)
	@Column(name = "deed_status")
	private DeedStatus deedStatus;

	@JdbcTypeCode(SqlTypes.ARRAY)
	@Column(nullable = false, columnDefinition = "text[]")
	private List<String> facades = new ArrayList<>();

	@Column(name = "mortgage_eligible", nullable = false)
	private boolean mortgageEligible;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private tr.com.yavuzduran.common.Visibility visibility = tr.com.yavuzduran.common.Visibility.PRIVATE;

	@Column(nullable = false)
	private String description = "";

	protected Listing() {
	}

	public Listing(UUID ownerUserId) {
		this.ownerUserId = ownerUserId;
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

	public String getTitle() {
		return title;
	}

	public ListingStatus getStatus() {
		return status;
	}

	public String getContactName() {
		return contactName;
	}

	public String getContactPhone() {
		return contactPhone;
	}

	public String getSource() {
		return source;
	}

	public Integer getProvinceId() {
		return provinceId;
	}

	public Integer getDistrictId() {
		return districtId;
	}

	public UUID getNeighbourhoodId() {
		return neighbourhoodId;
	}

	public String getAddress() {
		return address;
	}

	public BigDecimal getPrice() {
		return price;
	}

	public Integer getAreaGross() {
		return areaGross;
	}

	public Integer getAreaNet() {
		return areaNet;
	}

	public String getRoomType() {
		return roomType;
	}

	public String getFloor() {
		return floor;
	}

	public Integer getBuildingAge() {
		return buildingAge == null ? null : buildingAge.intValue();
	}

	public DeedStatus getDeedStatus() {
		return deedStatus;
	}

	public List<Facade> getFacades() {
		return facades.stream().map(Facade::valueOf).toList();
	}

	public boolean isMortgageEligible() {
		return mortgageEligible;
	}

	public String getDescription() {
		return description;
	}

	void assignTo(UUID ownerUserId) {
		this.ownerUserId = ownerUserId;
	}

	void update(Details d) {
		this.dealType = d.dealType();
		this.propertyType = d.propertyType();
		this.title = d.title();
		this.status = d.status();
		this.contactName = d.contactName();
		this.contactPhone = d.contactPhone();
		this.source = d.source();
		this.provinceId = d.provinceId();
		this.districtId = d.districtId();
		this.neighbourhoodId = d.neighbourhoodId();
		this.address = d.address();
		this.price = d.price();
		this.areaGross = d.areaGross();
		this.areaNet = d.areaNet();
		this.roomType = d.roomType();
		this.floor = d.floor();
		this.buildingAge = d.buildingAge() == null ? null : d.buildingAge().shortValue();
		this.deedStatus = d.deedStatus();
		this.facades = new ArrayList<>(d.facades().stream().distinct().map(Enum::name).toList());
		this.mortgageEligible = d.mortgageEligible();
	}

	void replaceDescription(String description) {
		this.description = description == null ? "" : description;
	}

	/** Appends a labelled block; existing text is never changed (CLAUDE.md rule 5). */
	void appendBlock(String block) {
		description = description.isBlank() ? block : description.stripTrailing() + "\n\n" + block;
	}

	record Details(DealType dealType, PropertyType propertyType, String title, ListingStatus status,
			String contactName, String contactPhone, String source, Integer provinceId, Integer districtId,
			UUID neighbourhoodId, String address, BigDecimal price, Integer areaGross, Integer areaNet,
			String roomType, String floor, Integer buildingAge, DeedStatus deedStatus, List<Facade> facades,
			boolean mortgageEligible) {
	}

	public tr.com.yavuzduran.common.Visibility getVisibility() {
		return visibility;
	}

	void changeVisibility(tr.com.yavuzduran.common.Visibility visibility) {
		this.visibility = visibility == null ? tr.com.yavuzduran.common.Visibility.PRIVATE : visibility;
	}

}
