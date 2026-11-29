package tr.com.yavuzduran.customer.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import tr.com.yavuzduran.customer.Temperature;

/**
 * Create/update form of a customer.
 *
 * @param ownerUserId assigned agent; only the office admin may set it, agents always own what they create
 * @param source      where the customer came from (referral, portal, import …)
 */
public record CustomerRequest(
		@NotBlank @Size(max = 160) String fullName,
		@Size(max = 32) String phone,
		@Email @Size(max = 254) String email,
		@NotNull Temperature temperature,
		@Min(0) @Max(100) int score,
		@DecimalMin("0") @Digits(integer = 13, fraction = 2) BigDecimal budgetMin,
		@DecimalMin("0") @Digits(integer = 13, fraction = 2) BigDecimal budgetMax,
		@Size(max = 1000) String budgetNote,
		@Size(max = 100_000) String description,
		@Size(max = 20) List<@NotBlank @Size(max = 60) String> tags,
		UUID ownerUserId,
		@Size(max = 120) String source) {
}
