package tr.com.yavuzduran.reporting;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.reporting.dto.AnalyticsResponse;
import tr.com.yavuzduran.reporting.dto.AnalyticsResponse.AgentStatsResponse;
import tr.com.yavuzduran.reporting.dto.AnalyticsResponse.CountResponse;
import tr.com.yavuzduran.reporting.dto.AnalyticsResponse.PoolStatsResponse;
import tr.com.yavuzduran.tenant.TenantContext;
import tr.com.yavuzduran.user.User;
import tr.com.yavuzduran.user.UserService;

/**
 * Read-only reports (#19). Reporting is the one place that reads several features' tables directly, with
 * aggregate SQL instead of loading every entity through the services. Every query runs under the office's RLS and
 * additionally filters by tenant and, for agents, by owner.
 */
@Service
public class AnalyticsService {

	private static final List<String> FUNNEL = List.of("HOT", "POSITIVE", "WARM", "COLD", "PASSIVE");

	private final JdbcTemplate jdbc;

	private final UserService users;

	AnalyticsService(JdbcTemplate jdbc, UserService users) {
		this.jdbc = jdbc;
		this.users = users;
	}

	@Transactional(readOnly = true)
	public AnalyticsResponse analytics(CurrentUser user, UUID agentUserId) {
		UUID tenant = TenantContext.require();
		// null = the whole office (admins only)
		UUID owner = user.isOfficeAdmin() ? agentUserId : user.userId();

		var byTemperature = new LinkedHashMap<String, Long>();
		FUNNEL.forEach(t -> byTemperature.put(t, 0L));
		jdbc.query("select temperature, count(*) from customers where tenant_id = ? and (?::uuid is null or "
				+ "owner_user_id = ?) group by temperature", rs -> {
					byTemperature.put(rs.getString(1), rs.getLong(2));
				}, tenant, owner, owner);
		var temperatures = byTemperature.entrySet().stream().map(e -> new CountResponse(e.getKey(), e.getValue())).toList();

		var projects = jdbc.query("select p.name, count(c.id) from projects p join customers c on c.tenant_id = p.tenant_id "
				+ "and app_has_tag(c.tags, p.name) where p.tenant_id = ? and (?::uuid is null or c.owner_user_id = ?) "
				+ "group by p.name order by count(c.id) desc, p.name limit 15",
				(rs, i) -> new CountResponse(rs.getString(1), rs.getLong(2)), tenant, owner, owner);

		var budgets = new LinkedHashMap<String, Long>();
		for (String band : List.of("0-2M", "2-5M", "5-10M", "10-20M", "20M+", "NONE")) {
			budgets.put(band, 0L);
		}
		jdbc.query("select case when b is null then 'NONE' when b < 2000000 then '0-2M' when b < 5000000 then '2-5M' "
				+ "when b < 10000000 then '5-10M' when b < 20000000 then '10-20M' else '20M+' end, count(*) "
				+ "from (select coalesce(budget_max, budget_min) b from customers where tenant_id = ? "
				+ "and (?::uuid is null or owner_user_id = ?)) x group by 1", rs -> {
					budgets.put(rs.getString(1), rs.getLong(2));
				}, tenant, owner, owner);

		Timestamp since = Timestamp.from(Instant.now().minus(30, ChronoUnit.DAYS));
		Timestamp now = Timestamp.from(Instant.now());
		var agents = new ArrayList<AgentStatsResponse>();
		for (User u : users.list()) {
			if (owner != null ? !u.getId().equals(owner) : !u.isActive()) {
				continue;
			}
			UUID id = u.getId();
			agents.add(new AgentStatsResponse(id, u.getFullName(),
					count("select count(*) from customers where tenant_id = ? and owner_user_id = ?", tenant, id),
					count("select count(*) from customers where tenant_id = ? and owner_user_id = ? "
							+ "and temperature in ('HOT', 'POSITIVE')", tenant, id),
					count("select count(*) from interactions where tenant_id = ? and author_user_id = ? "
							+ "and source in ('TEXT', 'CALL', 'MEETING', 'VOICE') and occurred_at >= ?", tenant, id, since),
					count("select count(*) from tasks where tenant_id = ? and assignee_user_id = ? and done_at >= ?",
							tenant, id, since),
					count("select count(*) from tasks where tenant_id = ? and assignee_user_id = ? and done_at is null "
							+ "and due_at < ?", tenant, id, now),
					count("select count(*) from matches m join inquiries i on i.tenant_id = m.tenant_id and i.id = m.inquiry_id "
							+ "where m.tenant_id = ? and i.owner_user_id = ? and m.status = 'CONTACTED' and m.updated_at >= ?",
							tenant, id, since)
							+ count("select count(*) from pool_matches m join inquiries i on i.tenant_id = m.tenant_id "
									+ "and i.id = m.inquiry_id where m.tenant_id = ? and i.owner_user_id = ? "
									+ "and m.status = 'CONTACTED' and m.updated_at >= ?", tenant, id, since)));
		}

		var pool = new PoolStatsResponse(
				count("select count(*) from listings where tenant_id = ? and visibility <> 'PRIVATE' "
						+ "and (?::uuid is null or owner_user_id = ?)", tenant, owner, owner),
				count("select count(*) from inquiries where tenant_id = ? and visibility <> 'PRIVATE' "
						+ "and (?::uuid is null or owner_user_id = ?)", tenant, owner, owner),
				count("select count(*) from pool_matches m join inquiries i on i.tenant_id = m.tenant_id "
						+ "and i.id = m.inquiry_id where m.tenant_id = ? and m.active "
						+ "and (?::uuid is null or i.owner_user_id = ?)", tenant, owner, owner),
				count("select count(*) from contact_requests where tenant_id = ? "
						+ "and (?::uuid is null or requester_user_id = ?)", tenant, owner, owner),
				count("select count(*) from contact_requests r left join listings l on r.subject_type = 'LISTING' "
						+ "and l.id = r.subject_id left join inquiries i on r.subject_type = 'INQUIRY' and i.id = r.subject_id "
						+ "where r.target_tenant_id = ? and (?::uuid is null or l.owner_user_id = ? or i.owner_user_id = ?)",
						tenant, owner, owner, owner),
				count("select count(*) from contact_requests where tenant_id = ? and status = 'ACCEPTED' "
						+ "and (?::uuid is null or requester_user_id = ?)", tenant, owner, owner));

		return new AnalyticsResponse(temperatures, projects,
				budgets.entrySet().stream().map(e -> new CountResponse(e.getKey(), e.getValue())).toList(), agents, pool);
	}

	private long count(String sql, Object... args) {
		Long value = jdbc.queryForObject(sql, Long.class, args);
		return value == null ? 0 : value;
	}

	static Map<String, Long> empty() {
		return Map.of();
	}

}
