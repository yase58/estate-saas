package tr.com.yavuzduran.platform.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Settings an office admin changes for the office (#18). */
public record OfficeSettings(@Min(1) @Max(90) int coolingAlertDays) {
}
