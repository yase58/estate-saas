package tr.com.yavuzduran.task.dto;

import java.time.Instant;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** @param customerId optional; a task can also be a general reminder */
public record TaskRequest(UUID customerId, @NotBlank @Size(max = 200) String title, @Size(max = 2000) String notes,
		@NotNull Instant dueAt) {
}
