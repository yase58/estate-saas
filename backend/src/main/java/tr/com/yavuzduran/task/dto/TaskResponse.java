package tr.com.yavuzduran.task.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

import tr.com.yavuzduran.customer.Temperature;

/**
 * A task with what the to-do list shows about its customer (name, phone to call, projects, status).
 */
public record TaskResponse(UUID id, String title, @Schema(nullable = true) String notes, Instant dueAt,
		@Schema(nullable = true) Instant doneAt, UUID assigneeUserId, @Schema(nullable = true) UUID customerId,
		@Schema(nullable = true) String customerName, @Schema(nullable = true) String customerPhone,
		@Schema(nullable = true) Temperature customerTemperature, List<String> customerTags) {
}
