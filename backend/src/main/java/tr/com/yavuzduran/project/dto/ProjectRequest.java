package tr.com.yavuzduran.project.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import tr.com.yavuzduran.project.ProjectCategory;

/** Create/edit form of a project. The description is changed only through its own endpoint. */
public record ProjectRequest(
		@NotBlank @Size(max = 60) String name,
		@NotNull ProjectCategory category,
		@Size(max = 300) String location,
		@Size(max = 20) List<@NotBlank @Size(max = 20) String> roomTypes,
		@DecimalMin("0") @Digits(integer = 13, fraction = 2) BigDecimal priceMin,
		@DecimalMin("0") @Digits(integer = 13, fraction = 2) BigDecimal priceMax,
		@Size(max = 2000) String paymentPlan,
		LocalDate deliveryDate,
		@Size(max = 5000) String highlights) {
}
