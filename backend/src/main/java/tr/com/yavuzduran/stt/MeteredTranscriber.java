package tr.com.yavuzduran.stt;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import tr.com.yavuzduran.common.AppProperties;
import tr.com.yavuzduran.tenant.TenantContext;
import tr.com.yavuzduran.tenant.TenantService;

/**
 * Speech-to-text for the current office, metered per calendar month (business time zone) against the plan's minute
 * quota (#15). Features call this, not {@link SpeechToText} directly.
 */
@Service
public class MeteredTranscriber {

	private final SpeechToText speechToText;

	private final TenantService tenants;

	private final JdbcTemplate jdbc;

	private final ZoneId zone;

	MeteredTranscriber(SpeechToText speechToText, TenantService tenants, JdbcTemplate jdbc, AppProperties properties) {
		this.speechToText = speechToText;
		this.tenants = tenants;
		this.jdbc = jdbc;
		this.zone = properties.timezone();
	}

	/** @throws TranscriptionException when the office used up this month's minutes (message contains "quota") */
	public String transcribe(Path audio, String contentType) {
		Integer maxMinutes = tenants.current().getMaxSttMinutes();
		if (maxMinutes != null && secondsThisMonth() >= maxMinutes * 60L) {
			throw new TranscriptionException("Monthly speech-to-text quota reached");
		}
		Transcript transcript = speechToText.transcribe(audio, contentType);
		record(transcript.audioSeconds());
		return transcript.text();
	}

	/** Seconds transcribed this month in the current office. */
	public long secondsThisMonth() {
		var seconds = jdbc.queryForList("select seconds from stt_usage where tenant_id = ? and month = ?", Long.class,
				TenantContext.require(), month());
		return seconds.isEmpty() ? 0 : seconds.getFirst();
	}

	private void record(long seconds) {
		UUID tenant = TenantContext.require();
		jdbc.update("insert into stt_usage (tenant_id, month, seconds) values (?, ?, ?) on conflict (tenant_id, month) "
				+ "do update set seconds = stt_usage.seconds + excluded.seconds, updated_at = now()", tenant, month(),
				seconds);
	}

	private LocalDate month() {
		return LocalDate.now(zone).withDayOfMonth(1);
	}

}
