package tr.com.yavuzduran.briefing.dto;

import java.time.Instant;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

import tr.com.yavuzduran.customer.Temperature;

/** @param days since the last contact (or since the customer was added, if never contacted) */
public record CoolingCustomerResponse(UUID id, String fullName, @Schema(nullable = true) String phone, Temperature temperature,
		@Schema(nullable = true) Instant lastContactAt, long days) {
}
