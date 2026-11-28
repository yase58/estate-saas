package tr.com.yavuzduran.tenant;

import java.util.Optional;
import java.util.UUID;

/**
 * The office (tenant) the current code runs for. Bound per request by the authentication filter, and by background
 * jobs from their tenant-id parameter (ADR-0003). Nothing that touches tenant data may run without it: queries
 * outside a tenant scope see no rows (Hibernate filter + PostgreSQL RLS).
 */
public final class TenantContext {

	private static final ScopedValue<UUID> TENANT = ScopedValue.newInstance();

	private TenantContext() {
	}

	public static Optional<UUID> current() {
		return TENANT.isBound() ? Optional.of(TENANT.get()) : Optional.empty();
	}

	public static UUID require() {
		return current().orElseThrow(() -> new IllegalStateException("No tenant bound to the current scope"));
	}

	public static void run(UUID tenantId, Runnable action) {
		ScopedValue.where(TENANT, requireNonNull(tenantId)).run(action);
	}

	public static <T, X extends Throwable> T call(UUID tenantId, ScopedValue.CallableOp<T, X> action) throws X {
		return ScopedValue.where(TENANT, requireNonNull(tenantId)).call(action);
	}

	private static UUID requireNonNull(UUID tenantId) {
		if (tenantId == null) {
			throw new IllegalArgumentException("tenantId must not be null");
		}
		return tenantId;
	}

}
