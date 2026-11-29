package tr.com.yavuzduran.briefing;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.UUID;

import org.jobrunr.jobs.annotations.Job;
import org.jobrunr.jobs.annotations.Recurring;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.briefing.dto.BriefingResponse;
import tr.com.yavuzduran.briefing.dto.CoolingCustomerResponse;
import tr.com.yavuzduran.customer.CustomerService;
import tr.com.yavuzduran.matching.MatchFilter;
import tr.com.yavuzduran.matching.MatchStatus;
import tr.com.yavuzduran.matching.MatchingService;
import tr.com.yavuzduran.matching.PoolMatchingService;
import tr.com.yavuzduran.push.PushService;
import tr.com.yavuzduran.task.TaskService;
import tr.com.yavuzduran.tenant.TenantContext;
import tr.com.yavuzduran.tenant.TenantService;
import tr.com.yavuzduran.user.User;
import tr.com.yavuzduran.user.UserService;

/**
 * Morning briefing and cooling-customer alerts (#18), all rule-based. Every morning each open office first gets
 * automatic follow-ups for hot/positive customers not contacted for its number of days, then each user with a
 * subscribed browser gets a push with the day's summary. The same summary is on the tasks screen.
 */
@Service
public class BriefingService {

	private static final Logger log = LoggerFactory.getLogger(BriefingService.class);

	private static final int MAX_ITEMS = 10;

	private final TaskService tasks;

	private final CustomerService customers;

	private final MatchingService matches;

	private final PoolMatchingService poolMatches;

	private final TenantService tenants;

	private final UserService users;

	private final PushService push;

	private final JdbcTemplate jdbc;

	private final Clock clock;

	BriefingService(TaskService tasks, CustomerService customers, MatchingService matches,
			PoolMatchingService poolMatches, TenantService tenants, UserService users, PushService push,
			JdbcTemplate jdbc, Clock clock) {
		this.tasks = tasks;
		this.customers = customers;
		this.matches = matches;
		this.poolMatches = poolMatches;
		this.tenants = tenants;
		this.users = users;
		this.push = push;
		this.jdbc = jdbc;
		this.clock = clock;
	}

	public BriefingResponse briefing(CurrentUser user) {
		var agenda = tasks.agenda(user);
		int days = tenants.current().getCoolingAlertDays();
		Instant now = clock.instant();
		var allCooling = customers.cooling(user, now.minus(Duration.ofDays(days)));
		var cooling = allCooling.stream()
			.limit(MAX_ITEMS)
			.map(c -> {
				Instant since = c.getLastContactAt() != null ? c.getLastContactAt() : c.getCreatedAt();
				return new CoolingCustomerResponse(c.getId(), c.getFullName(), c.getPhone(), c.getTemperature(),
						c.getLastContactAt(), ChronoUnit.DAYS.between(since, now));
			})
			.toList();
		var newMatches = matches.list(user, new MatchFilter(null, null, null, null, null, null, MatchStatus.NEW))
			.stream()
			.filter(m -> user.isOfficeAdmin() ? true : m.agentUserId().equals(user.userId()))
			.toList();
		var pool = poolMatches.newSince(user, now.minus(Duration.ofDays(1)))
			.stream()
			.filter(m -> m.agentUserId().equals(user.userId()) || user.isOfficeAdmin())
			.toList();
		return new BriefingResponse(agenda.today(), agenda.todayTasks(), agenda.overdue(), cooling, days,
				allCooling.size(), newMatches.stream().limit(MAX_ITEMS).toList(), pool.stream().limit(MAX_ITEMS).toList(),
				newMatches.size() + pool.size());
	}

	@Recurring(id = "morning-briefing", cron = "0 8 * * *", zoneId = "Europe/Istanbul")
	@Job(name = "Morning briefing and cooling-customer follow-ups")
	public void morning() {
		for (UUID office : jdbc.queryForList("select * from app_active_office_ids()", UUID.class)) {
			try {
				TenantContext.run(office, this::morningInCurrentOffice);
			}
			catch (RuntimeException ex) {
				// one office's problem must not stop the others' morning
				log.error("Morning briefing failed for tenant {}", office, ex);
			}
		}
	}

	/** One office's morning: follow-ups first, so they are in the summary; then the pushes. */
	void morningInCurrentOffice() {
		int created = tasks.createCoolingFollowUps(tenants.current().getCoolingAlertDays());
		if (created > 0) {
			log.info("Created {} cooling-customer follow-ups in tenant {}", created, TenantContext.require());
		}
		for (User u : new ArrayList<>(users.list())) {
			if (!u.isActive() || !push.hasDevices(u.getId())) {
				continue;
			}
			var briefing = briefing(new CurrentUser(u.getId(), TenantContext.require(), u.getRole()));
			if (briefing.isEmpty()) {
				continue;
			}
			push.notify(u.getId(), "Günaydın " + u.getFullName().split(" ")[0], summary(briefing), "/tasks");
		}
	}

	static String summary(BriefingResponse b) {
		var parts = new ArrayList<String>();
		if (!b.today().isEmpty()) {
			parts.add(b.today().size() + " görev bugün");
		}
		if (!b.overdue().isEmpty()) {
			parts.add(b.overdue().size() + " geciken");
		}
		if (b.coolingTotal() > 0) {
			parts.add(b.coolingTotal() + " soğuyan müşteri");
		}
		if (b.newMatchTotal() > 0) {
			parts.add(b.newMatchTotal() + " yeni eşleşme");
		}
		return String.join(", ", parts) + ".";
	}

}
