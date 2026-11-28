package tr.com.yavuzduran.customer.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import tr.com.yavuzduran.customer.Temperature;

public record StatusRequest(@NotNull Temperature temperature, @Min(0) @Max(100) int score) {
}
