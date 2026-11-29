package tr.com.yavuzduran.importing.dto;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** @param mergeIntoCustomerId required for MERGE */
public record ImportRow(@Size(max = 200) String name, @Size(max = 40) String phone, @Size(max = 254) String email,
		@NotNull ImportAction action, UUID mergeIntoCustomerId) {
}
