package tr.com.yavuzduran.importing.dto;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * @param tags        added to every created or merged customer
 * @param source      stored on created customers, e.g. "Rehber" or "Fuar 2026"
 * @param ownerUserId office admins may import for another agent
 */
public record ContactImportRequest(@NotNull @Size(max = 5000) List<@Valid @NotNull ImportRow> rows,
		@Size(max = 20) List<@NotBlank @Size(max = 60) String> tags, @Size(max = 120) String source,
		UUID ownerUserId) {
}
