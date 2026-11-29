package tr.com.yavuzduran.task;

import java.time.Instant;
import java.util.UUID;

/** An open task as it appears in a calendar feed (#26). */
public record CalendarTask(UUID id, String title, String notes, Instant dueAt, Instant updatedAt, UUID customerId,
		String customerName) {
}
