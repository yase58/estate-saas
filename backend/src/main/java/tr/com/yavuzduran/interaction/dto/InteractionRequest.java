package tr.com.yavuzduran.interaction.dto;

import java.time.Instant;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

import tr.com.yavuzduran.interaction.InteractionSource;

/** A manually entered entry; {@code occurredAt} defaults to now. Only TEXT, CALL and MEETING may be entered by hand. */
public record InteractionRequest(@NotNull InteractionSource source, @NotBlank @Size(max = 20_000) String body,
		@PastOrPresent Instant occurredAt) {
}
