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

}
