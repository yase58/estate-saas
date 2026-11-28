package tr.com.yavuzduran.location;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import tr.com.yavuzduran.tenant.TenantEntity;

/** A neighbourhood of a district, maintained by the office so that inquiries and listings use the same names. */
@Entity
@Table(name = "neighbourhoods")
public class Neighbourhood extends TenantEntity {

	@Column(name = "district_id", nullable = false, updatable = false)
	private int districtId;

	@Column(nullable = false)
	private String name;

	protected Neighbourhood() {
	}

	Neighbourhood(int districtId, String name) {
		this.districtId = districtId;
		this.name = name;
	}

	public int getDistrictId() {
		return districtId;
	}

	public String getName() {
		return name;
	}

}
