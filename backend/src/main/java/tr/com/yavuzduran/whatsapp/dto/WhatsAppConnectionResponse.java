package tr.com.yavuzduran.whatsapp.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * @param webhookPath  callback URL path under the site origin, to paste into the Meta app
 * @param verifyToken  the "Verify token" to paste next to it
 * @param lastEventAt  when the last webhook arrived
 * @param lastError    the last processing problem, if any
 */
public record WhatsAppConnectionResponse(boolean connected, @Schema(nullable = true) String phoneNumberId,
		@Schema(nullable = true) String displayPhone, @Schema(nullable = true) String webhookPath,
		@Schema(nullable = true) String verifyToken, @Schema(nullable = true) Instant lastEventAt,
		@Schema(nullable = true) String lastError) {

	public static WhatsAppConnectionResponse none() {
		return new WhatsAppConnectionResponse(false, null, null, null, null, null, null);
	}

}
