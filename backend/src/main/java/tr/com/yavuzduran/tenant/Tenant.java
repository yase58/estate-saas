package tr.com.yavuzduran.tenant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import tr.com.yavuzduran.common.BaseEntity;

/** A real-estate office. RLS lets a connection see only the row of its own tenant. */
@Entity
@Table(name = "tenants")
public class Tenant extends BaseEntity {

	@Column(nullable = false)
	private String name;

	@Column(nullable = false)
	private boolean active = true;

	/** The platform operator's own office (V16); never a customer office. */
	@Column(nullable = false, updatable = false)
	private boolean platform;

	@Column(nullable = false)
	private String plan = "STANDARD";

	/** Quotas; null means unlimited. */
	@Column(name = "max_users")
	private Integer maxUsers;

	@Column(name = "max_storage_mb")
	private Integer maxStorageMb;

	@Column(name = "max_stt_minutes")
	private Integer maxSttMinutes;

	@Column(name = "cooling_alert_days", nullable = false)
	private int coolingAlertDays = 7;

	protected Tenant() {
	}

	public Tenant(java.util.UUID id, String name) {
		setId(id);
		this.name = name;
	}

	public String getName() {
		return name;
	}

	public void rename(String name) {
		this.name = name;
	}

	public boolean isPlatform() {
		return platform;
	}

	/** The platform office; the flag is written only on insert, so it must be set before the office is saved. */
	static Tenant platformOffice(java.util.UUID id) {
		var tenant = new Tenant(id, "Platform");
		tenant.platform = true;
		return tenant;
	}

	public boolean isActive() {
		return active;
	}

	public String getPlan() {
		return plan;
	}

	public Integer getMaxUsers() {
		return maxUsers;
	}

	public Integer getMaxStorageMb() {
		return maxStorageMb;
	}

	public Integer getMaxSttMinutes() {
		return maxSttMinutes;
	}

	/** Platform settings, changed by the platform operator only. */
	public void configure(String name, boolean active, String plan, Integer maxUsers, Integer maxStorageMb,
			Integer maxSttMinutes) {
		this.name = name;
		this.active = active;
		this.plan = plan;
		this.maxUsers = maxUsers;
		this.maxStorageMb = maxStorageMb;
		this.maxSttMinutes = maxSttMinutes;
	}

	public int getCoolingAlertDays() {
		return coolingAlertDays;
	}

	/** Office setting, changed by the office admin (#18). */
	public void changeCoolingAlertDays(int days) {
		this.coolingAlertDays = days;
	}

}
