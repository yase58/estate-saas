package tr.com.yavuzduran;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import tr.com.yavuzduran.support.Fixtures;
import tr.com.yavuzduran.support.IntegrationTest;
import tr.com.yavuzduran.tenant.TenantContext;
import tr.com.yavuzduran.tenant.TenantJobHandler;
import tr.com.yavuzduran.tenant.TenantJobRequest;
import tr.com.yavuzduran.tenant.TenantJobs;
import tr.com.yavuzduran.user.Role;

/** A job enqueued in a request runs on a JobRunr worker inside the same tenant. */
@IntegrationTest
@Import(TenantJobTest.Config.class)
class TenantJobTest {

	static final Map<UUID, Long> SEEN_USERS = new ConcurrentHashMap<>();

	@Autowired
	TenantJobs jobs;

	@Autowired
	Fixtures fixtures;

	@Test
	void jobRunsInTheTenantItWasEnqueuedFor() throws Exception {
		UUID office = fixtures.office("Jobs");
		fixtures.user(office, Role.AGENT);
		fixtures.user(office, Role.AGENT);
		UUID marker = UUID.randomUUID();

		TenantContext.run(office, () -> jobs.enqueue(tenant -> new CountUsersJob(tenant, marker)));

		Instant deadline = Instant.now().plus(Duration.ofSeconds(60));
		while (!SEEN_USERS.containsKey(marker) && Instant.now().isBefore(deadline)) {
			Thread.sleep(200);
		}
		assertThat(SEEN_USERS).containsEntry(marker, 2L);
	}

	public record CountUsersJob(UUID tenantId, UUID marker) implements TenantJobRequest {

		@Override
		public Class<CountUsersHandler> getJobRequestHandler() {
			return CountUsersHandler.class;
		}

	}

	public static class CountUsersHandler extends TenantJobHandler<CountUsersJob> {

		private final JdbcTemplate jdbc;

		public CountUsersHandler(JdbcTemplate jdbc) {
			this.jdbc = jdbc;
		}

		@Override
		protected void handle(CountUsersJob job) {
			SEEN_USERS.put(job.marker(), jdbc.queryForObject("select count(*) from users", Long.class));
		}

	}

	@TestConfiguration(proxyBeanMethods = false)
	static class Config {

		@Bean
		CountUsersHandler countUsersHandler(JdbcTemplate jdbc) {
			return new CountUsersHandler(jdbc);
		}

	}

}
