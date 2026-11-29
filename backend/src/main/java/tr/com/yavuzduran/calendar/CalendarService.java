package tr.com.yavuzduran.calendar;

import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.calendar.dto.CalendarFeedResponse;
import tr.com.yavuzduran.common.SecretBox;
import tr.com.yavuzduran.task.TaskService;
import tr.com.yavuzduran.tenant.TenantContext;

/**
 * Calendar subscription feeds (#26): each user may have one private link that calendar apps poll for the user's
 * open tasks. The link is the only credential, so it is long and random, found by its hash and replaceable.
 */
@Service
public class CalendarService {

	static final String PATH = "/api/calendar/ics/";

	/** Tasks that were due up to this long ago still show, so recent misses stay visible. */
	static final Duration PAST = Duration.ofDays(30);

	private final CalendarFeedRepository feeds;

	private final TaskService tasks;

	private final SecretBox secrets;

	private final JdbcTemplate jdbc;

	private final TransactionTemplate tx;

	private final Clock clock;

	CalendarService(CalendarFeedRepository feeds, TaskService tasks, SecretBox secrets, JdbcTemplate jdbc,
			TransactionTemplate tx, Clock businessClock) {
		this.feeds = feeds;
		this.tasks = tasks;
		this.secrets = secrets;
		this.jdbc = jdbc;
		this.tx = tx;
		this.clock = businessClock;
	}

	@Transactional(readOnly = true)
	public CalendarFeedResponse get(CurrentUser user) {
		return feeds.findByUserId(user.userId()).map(this::response).orElse(new CalendarFeedResponse(null, null));
	}

	/** Creates the user's link, or replaces it: the old link stops working at once. */
	@Transactional
	public CalendarFeedResponse renew(CurrentUser user) {
		String token = SecretBox.randomToken();
		byte[] hash = SecretBox.sha256(token);
		String sealed = secrets.encrypt(token);
		var feed = feeds.findByUserId(user.userId()).orElse(null);
		if (feed == null) {
			feed = feeds.save(new CalendarFeed(user.userId(), hash, sealed));
		}
		else {
			feed.replaceToken(hash, sealed);
		}
		return response(feed);
	}

	@Transactional
	public void revoke(CurrentUser user) {
		feeds.findByUserId(user.userId()).ifPresent(feeds::delete);
	}

	/** The feed for a link, or empty when the link is unknown, revoked, or its user or office is no longer active. */
	public Optional<String> render(String token, String appUrl) {
		if (token == null || !token.matches("^[A-Za-z0-9_-]{43}$")) {
			return Optional.empty();
		}
		var owners = jdbc.queryForList("select tenant_id, user_id from calendar_feed_owner(?)", SecretBox.sha256(token));
		if (owners.isEmpty()) {
			return Optional.empty();
		}
		UUID tenant = (UUID) owners.getFirst().get("tenant_id");
		UUID user = (UUID) owners.getFirst().get("user_id");
		var now = clock.instant();
		return Optional.of(TenantContext.call(tenant,
				() -> tx.execute(s -> IcsWriter.write(tasks.calendar(user, now.minus(PAST)), now, appUrl))));
	}

	private CalendarFeedResponse response(CalendarFeed feed) {
		return new CalendarFeedResponse(PATH + secrets.decrypt(feed.getTokenSealed()) + ".ics", feed.getCreatedAt());
	}

}
