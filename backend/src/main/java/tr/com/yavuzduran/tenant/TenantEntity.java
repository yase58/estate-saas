package tr.com.yavuzduran.tenant;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;

import org.hibernate.annotations.TenantId;

import tr.com.yavuzduran.common.BaseEntity;

/** Base class for every tenant-owned entity: Hibernate filters reads and fills {@code tenant_id} on insert. */
@MappedSuperclass
public abstract class TenantEntity extends BaseEntity {

	@TenantId
	@Column(name = "tenant_id", nullable = false, updatable = false)
	private UUID tenantId;

	public UUID getTenantId() {
		return tenantId;
	}

}
