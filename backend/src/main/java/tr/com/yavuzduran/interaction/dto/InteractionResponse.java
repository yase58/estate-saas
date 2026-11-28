package tr.com.yavuzduran.interaction.dto;

import java.time.Instant;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

import tr.com.yavuzduran.interaction.Interaction;
import tr.com.yavuzduran.interaction.InteractionSource;

public record InteractionResponse(UUID id, UUID customerId, UUID authorUserId,
		@Schema(nullable = true) String authorName, InteractionSource source, String body, Instant occurredAt,
		Instant createdAt, Instant updatedAt) {

	public static InteractionResponse of(Interaction i, String authorName) {
		return new InteractionResponse(i.getId(), i.getCustomerId(), i.getAuthorUserId(), authorName, i.getSource(),
				i.getBody(), i.getOccurredAt(), i.getCreatedAt(), i.getUpdatedAt());
	}

}
