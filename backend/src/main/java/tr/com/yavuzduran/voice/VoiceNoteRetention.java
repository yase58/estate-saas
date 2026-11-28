package tr.com.yavuzduran.voice;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.jobrunr.jobs.annotations.Job;
import org.jobrunr.jobs.annotations.Recurring;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import tr.com.yavuzduran.common.AppProperties;
import tr.com.yavuzduran.tenant.TenantContext;

/** Same retention as customer voice notes (ADR-0007): recordings go after the retention period, transcripts stay. */
@Component
public class VoiceNoteRetention {

	private static final Logger log = LoggerFactory.getLogger(VoiceNoteRetention.class);

	private static final int BATCH = 200;

	private final JdbcTemplate jdbc;

	private final SubjectVoiceNoteService voiceNotes;

	private final int retentionDays;

	VoiceNoteRetention(JdbcTemplate jdbc, SubjectVoiceNoteService voiceNotes, AppProperties properties) {
		this.jdbc = jdbc;
		this.voiceNotes = voiceNotes;
		this.retentionDays = properties.audioRetentionDays();
	}

	@Recurring(id = "subject-audio-retention", cron = "45 3 * * *", zoneId = "Europe/Istanbul")
	@Job(name = "Delete old recordings of projects, listings and inquiries")
	public void purgeAll() {
		Instant cutoff = Instant.now().minus(retentionDays, ChronoUnit.DAYS);
		for (UUID tenant : jdbc.queryForList("select * from app_tenant_ids()", UUID.class)) {
			try {
				TenantContext.run(tenant, () -> purge(cutoff));
			}
			catch (RuntimeException ex) {
				log.error("Voice note retention failed for tenant {}", tenant, ex);
			}
		}
	}

	public int purge(Instant cutoff) {
		int total = 0;
		while (true) {
			var files = voiceNotes.expireAudio(cutoff, BATCH);
			for (String file : files) {
				try {
					voiceNotes.deleteFile(file);
				}
				catch (RuntimeException ex) {
					log.warn("Could not delete recording {}", file, ex);
				}
			}
			total += files.size();
			if (files.size() < BATCH) {
				return total;
			}
		}
	}

}
