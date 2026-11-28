package tr.com.yavuzduran.task.dto;

import java.time.Instant;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Edit or postpone a task. */
public record TaskUpdateRequest(@NotBlank @Size(max = 200) String title, @Size(max = 2000) String notes,
		@NotNull Instant dueAt) {
}
