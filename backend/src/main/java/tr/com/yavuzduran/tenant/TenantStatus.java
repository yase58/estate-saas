package tr.com.yavuzduran.tenant;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Whether an office is open, checked on every authenticated request so closing an office takes effect at once, not
 * when access tokens expire (#15). Cached briefly; the platform evicts an office when it changes it.
 */
@Component
public class TenantStatus {

	private static final Duration TTL = Duration.ofSeconds(30);

	private final JdbcTemplate jdbc;

	private final Map<UUID, Entry> cache = new ConcurrentHashMap<>();

	TenantStatus(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	public boolean isActive(UUID tenantId) {
		Instant now = Instant.now();
		Entry entry = cache.get(tenantId);
		if (entry == null || entry.until().isBefore(now)) {
			// read in the office's own context: RLS shows exactly this row
			boolean active = TenantContext.call(tenantId, () -> jdbc
				.queryForList("select active from tenants where id = ?", Boolean.class, tenantId)
				.stream()
				.findFirst()
				.orElse(false));
			entry = new Entry(active, now.plus(TTL));
			cache.put(tenantId, entry);
		}
		return entry.active();
	}

	public void evict(UUID tenantId) {
		cache.remove(tenantId);
	}

	private record Entry(boolean active, Instant until) {
	}

}
