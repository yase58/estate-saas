package tr.com.yavuzduran.whatsapp.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * From the user's Meta app: WhatsApp &gt; API setup (phone number id, access token) and App settings &gt; Basic (app
 * secret).
 */
public record WhatsAppConnectRequest(
		@NotBlank @Pattern(regexp = "^\\s*[0-9]{5,30}\\s*$", message = "Telefon numarası kimliği yalnızca rakamlardan oluşur") String phoneNumberId,
		@NotBlank @Size(max = 2000) String accessToken,
		@NotBlank @Size(max = 200) String appSecret) {
}
