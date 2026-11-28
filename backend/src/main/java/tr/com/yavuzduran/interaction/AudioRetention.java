package tr.com.yavuzduran.interaction;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.jobrunr.jobs.annotations.Job;
import org.jobrunr.jobs.annotations.Recurring;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import tr.com.yavuzduran.common.AppProperties;
import tr.com.yavuzduran.storage.FileStorage;
import tr.com.yavuzduran.tenant.TenantContext;

/**
 * Deletes voice recordings older than {@code app.audio-retention-days} (default 90, ADR-0007); transcripts stay.
 * Runs nightly; walks offices through {@code app_tenant_ids()} and works inside each tenant's context.
 */
@Component
public class AudioRetention {

	private static final Logger log = LoggerFactory.getLogger(AudioRetention.class);

	private static final int BATCH = 200;

	private final JdbcTemplate jdbc;

	private final InteractionRepository interactions;

	private final FileStorage storage;

	private final TransactionTemplate tx;

	private final int retentionDays;

	AudioRetention(JdbcTemplate jdbc, InteractionRepository interactions, FileStorage storage, TransactionTemplate tx,
			AppProperties properties) {
		this.jdbc = jdbc;
		this.interactions = interactions;
		this.storage = storage;
		this.tx = tx;
		this.retentionDays = properties.audioRetentionDays();
	}

	@Recurring(id = "audio-retention", cron = "30 3 * * *", zoneId = "Europe/Istanbul")
	@Job(name = "Delete old voice recordings")
	public void purgeAll() {
		Instant cutoff = Instant.now().minus(retentionDays, ChronoUnit.DAYS);
		for (UUID tenant : jdbc.queryForList("select * from app_tenant_ids()", UUID.class)) {
			try {
				int deleted = TenantContext.call(tenant, () -> purge(cutoff));
				if (deleted > 0) {
					log.info("Deleted {} voice recordings of tenant {}", deleted, tenant);
				}
			}
			catch (RuntimeException ex) {
				// one office's problem must not stop the clean-up of the others
				log.error("Audio retention failed for tenant {}", tenant, ex);
			}
		}
	}

	/** Deletes recordings of the current tenant created before {@code cutoff}; returns how many. */
	public int purge(Instant cutoff) {
		int total = 0;
		while (true) {
			List<String> files = new ArrayList<>();
			Integer done = tx.execute(s -> {
				var batch = interactions.findByAudioPathNotNullAndCreatedAtBeforeOrderByCreatedAt(cutoff,
						Limit.of(BATCH));
				Instant now = Instant.now();
				for (Interaction note : batch) {
					files.add(note.getAudioPath());
					note.audioDeleted(now);
				}
				return batch.size();
			});
			// files go only after the rows are committed; a leftover file is harmless, a dangling row is not
			for (String file : files) {
				try {
					storage.delete(file);
				}
				catch (RuntimeException ex) {
					log.warn("Could not delete recording {}", file, ex);
				}
			}
			total += done == null ? 0 : done;
			if (done == null || done < BATCH) {
				return total;
			}
		}
	}

}
