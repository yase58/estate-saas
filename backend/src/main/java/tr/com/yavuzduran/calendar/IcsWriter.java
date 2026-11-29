package tr.com.yavuzduran.calendar;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;

import tr.com.yavuzduran.task.CalendarTask;

/** Writes tasks as an iCalendar feed (RFC 5545): CRLF lines folded at 75 octets, text values escaped. */
final class IcsWriter {

	private static final DateTimeFormatter UTC = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);

	static final Duration LENGTH = Duration.ofMinutes(30);

	private final StringBuilder out = new StringBuilder();

	private IcsWriter() {
	}

	/** @param appUrl the site origin, for links back to the customer; may be null */
	static String write(List<CalendarTask> tasks, Instant now, String appUrl) {
		var w = new IcsWriter();
		w.line("BEGIN:VCALENDAR");
		w.line("VERSION:2.0");
		w.line("PRODID:-//Emlak CRM//Gorevler//TR");
		w.line("CALSCALE:GREGORIAN");
		w.line("METHOD:PUBLISH");
		w.line("X-WR-CALNAME:" + text("Emlak CRM görevleri"));
		w.line("X-WR-TIMEZONE:Europe/Istanbul");
		// how often calendar apps should poll; Apple honours it, Google polls on its own schedule
		w.line("REFRESH-INTERVAL;VALUE=DURATION:PT15M");
		w.line("X-PUBLISHED-TTL:PT15M");
		for (CalendarTask t : tasks) {
			w.line("BEGIN:VEVENT");
			w.line("UID:task-" + t.id() + "@emlak-crm");
			w.line("DTSTAMP:" + UTC.format(now));
			w.line("LAST-MODIFIED:" + UTC.format(t.updatedAt() == null ? now : t.updatedAt()));
			// edits change the due time or text; the sequence follows the last change so clients replace the event
			w.line("SEQUENCE:" + (t.updatedAt() == null ? 0 : t.updatedAt().getEpochSecond() / 60 % 1_000_000_000));
			w.line("DTSTART:" + UTC.format(t.dueAt()));
			w.line("DTEND:" + UTC.format(t.dueAt().plus(LENGTH)));
			w.line("SUMMARY:" + text(t.customerName() == null ? t.title() : t.title() + " – " + t.customerName()));
			var description = new StringBuilder();
			if (t.notes() != null) {
				description.append(t.notes());
			}
			if (t.customerName() != null) {
				description.append(description.isEmpty() ? "" : "\n\n").append("Müşteri: ").append(t.customerName());
			}
			if (!description.isEmpty()) {
				w.line("DESCRIPTION:" + text(description.toString()));
			}
			if (appUrl != null) {
				w.line("URL:" + appUrl + (t.customerId() == null ? "/tasks" : "/customers/" + t.customerId()));
			}
			w.line("STATUS:CONFIRMED");
			w.line("TRANSP:OPAQUE");
			w.line("BEGIN:VALARM");
			w.line("ACTION:DISPLAY");
			w.line("DESCRIPTION:" + text(t.title()));
			w.line("TRIGGER:-PT15M");
			w.line("END:VALARM");
			w.line("END:VEVENT");
		}
		w.line("END:VCALENDAR");
		return w.out.toString();
	}

	/** TEXT value escaping (RFC 5545 3.3.11). */
	static String text(String value) {
		return value.replace("\\", "\\\\")
			.replace(";", "\\;")
			.replace(",", "\\,")
			.replace("\r\n", "\n")
			.replace("\r", "\n")
			.replace("\n", "\\n");
	}

	/** Folds a content line at 75 octets without splitting a UTF-8 character. */
	private void line(String content) {
		int octets = 0;
		for (int i = 0; i < content.length();) {
			int cp = content.codePointAt(i);
			int size = new String(Character.toChars(cp)).getBytes(StandardCharsets.UTF_8).length;
			if (octets + size > 75) {
				out.append("\r\n ");
				octets = 1;
			}
			out.appendCodePoint(cp);
			octets += size;
			i += Character.charCount(cp);
		}
		out.append("\r\n");
	}

}
