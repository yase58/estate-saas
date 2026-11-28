package tr.com.yavuzduran.customer.dto;

import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Whether a phone number is already used in the office. Details of the existing customer are only returned when
 * the caller may see it; otherwise just the responsible agent's name.
 */
public record PhoneCheckResponse(@Schema(nullable = true) String phone, boolean exists,
		@Schema(nullable = true) UUID customerId, @Schema(nullable = true) String customerName,
		@Schema(nullable = true) String ownerName) {
}
