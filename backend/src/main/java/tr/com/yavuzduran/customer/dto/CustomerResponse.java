package tr.com.yavuzduran.customer.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import tr.com.yavuzduran.customer.Customer;
import tr.com.yavuzduran.customer.Temperature;

public record CustomerResponse(UUID id, UUID ownerUserId, String fullName, String phone, String email,
		Temperature temperature, int score, BigDecimal budgetMin, BigDecimal budgetMax, String budgetNote,
		String description, Instant lastContactAt, Instant createdAt, Instant updatedAt) {

	public static CustomerResponse of(Customer c) {
		return new CustomerResponse(c.getId(), c.getOwnerUserId(), c.getFullName(), c.getPhone(), c.getEmail(),
				c.getTemperature(), c.getScore(), c.getBudgetMin(), c.getBudgetMax(), c.getBudgetNote(),
				c.getDescription(), c.getLastContactAt(), c.getCreatedAt(), c.getUpdatedAt());
	}

}
