package tr.com.yavuzduran.calendar.dto;

import java.time.Instant;

/**
 * @param path the feed's path under the site origin, e.g. {@code /api/calendar/ics/…​.ics}; null when the user has
 *             no link
 */
public record CalendarFeedResponse(String path, Instant createdAt) {
}
