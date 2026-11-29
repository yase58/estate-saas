package tr.com.yavuzduran.push.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** The browser's {@code PushSubscription.toJSON()}: endpoint (a known push service) and keys. */
public record PushSubscriptionRequest(@NotBlank @Size(max = 2000) @Pattern(regexp = "https://.+") String endpoint,
		@NotBlank @Size(max = 200) String p256dh, @NotBlank @Size(max = 100) String auth) {
}
