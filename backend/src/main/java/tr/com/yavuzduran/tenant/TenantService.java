package tr.com.yavuzduran.tenant;

import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tr.com.yavuzduran.common.Ids;
import tr.com.yavuzduran.common.NotFoundException;

@Service
public class TenantService {

	private final TenantRepository tenants;

	private final JdbcTemplate jdbc;

	TenantService(TenantRepository tenants, JdbcTemplate jdbc) {
		this.tenants = tenants;
		this.jdbc = jdbc;
	}

	/** Whether any office exists at all (cross-tenant, via a SECURITY DEFINER function). */
	public boolean anyTenantExists() {
		return Boolean.TRUE.equals(jdbc.queryForObject("select app_has_any_tenant()", Boolean.class));
	}

	public boolean platformAdminExists() {
		return Boolean.TRUE.equals(jdbc.queryForObject("select app_has_platform_admin()", Boolean.class));
	}

	/** The platform operator's office; null until start-up created it. */
	UUID platformTenant() {
		return jdbc.queryForObject("select app_platform_tenant()", UUID.class);
	}

	/** Creates the platform office. Must be called inside {@code TenantContext} bound to {@code id}. */
	@Transactional
	Tenant createPlatform(UUID id) {
		requireContext(id);
		return tenants.save(Tenant.platformOffice(id));
	}

	/** Locks the current office's row, so quota checks and the inserts they guard do not race. */
	@Transactional
	public Tenant lockCurrent() {
		jdbc.queryForList("select id from tenants where id = ? for update", TenantContext.require());
		return current();
	}

	/** Creates a new office. Must be called inside {@code TenantContext} bound to {@code id}. */
	@Transactional
	public Tenant create(UUID id, String name) {
		requireContext(id);
		return tenants.save(new Tenant(id, name));
	}

	private static void requireContext(UUID id) {
		if (!id.equals(TenantContext.require())) {
			throw new IllegalStateException("Tenant context must match the new tenant id");
		}
	}

	@Transactional(readOnly = true)
	public Tenant current() {
		return tenants.findById(TenantContext.require()).orElseThrow(() -> new NotFoundException("Ofis bulunamadı"));
	}

	public static UUID newTenantId() {
		return Ids.newId();
	}

	@Transactional
	public void changeCoolingAlertDays(int days) {
		current().changeCoolingAlertDays(days);
	}

}
