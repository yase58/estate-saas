package tr.com.yavuzduran.platform.dto;

import java.time.Instant;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

/** An office as the platform operator sees it: settings and usage, no business data. */
public record OfficeResponse(UUID id, String name, boolean active, String plan,
		@Schema(nullable = true) Integer maxUsers, @Schema(nullable = true) Integer maxStorageMb,
		@Schema(nullable = true) Integer maxSttMinutes, Instant createdAt, long activeUsers, long sttMinutesThisMonth,
		long storageMb) {
}
