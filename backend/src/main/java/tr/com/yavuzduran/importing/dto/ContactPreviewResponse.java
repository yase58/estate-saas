package tr.com.yavuzduran.importing.dto;

import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * @param phone            normalised (E.164) when valid
 * @param existingCustomerId set only when the caller may see (and merge into) the existing customer
 * @param existingOwnerName  agent of the existing customer (also when the caller cannot see it)
 */
public record ContactPreviewResponse(int index, @Schema(nullable = true) String name,
		@Schema(nullable = true) String rawPhone, @Schema(nullable = true) String phone,
		@Schema(nullable = true) String email, PreviewStatus status, @Schema(nullable = true) String problem,
		@Schema(nullable = true) UUID existingCustomerId, @Schema(nullable = true) String existingName,
		@Schema(nullable = true) String existingOwnerName) {
}
