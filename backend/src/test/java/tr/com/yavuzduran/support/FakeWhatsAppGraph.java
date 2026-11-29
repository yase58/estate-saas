package tr.com.yavuzduran.support;

import java.nio.charset.StandardCharsets;

import tr.com.yavuzduran.whatsapp.WhatsAppGraph;

/** Accepts the token {@code good-token}; media files contain the text the fake speech-to-text returns. */
public class FakeWhatsAppGraph implements WhatsAppGraph {

	public static final String GOOD_TOKEN = "good-token";

	@Override
	public PhoneNumber phoneNumber(String phoneNumberId, String accessToken) {
		if (!GOOD_TOKEN.equals(accessToken)) {
			throw new WhatsAppGraphException("Invalid OAuth access token");
		}
		return new PhoneNumber("+90 555 000 " + phoneNumberId.substring(phoneNumberId.length() - 4), "Test Emlak");
	}

	@Override
	public Media media(String mediaId, String accessToken, long maxBytes) {
		if (!GOOD_TOKEN.equals(accessToken) || mediaId.startsWith("missing")) {
			throw new WhatsAppGraphException("Media not found");
		}
		return new Media(("Sesli mesajın metni " + mediaId).getBytes(StandardCharsets.UTF_8), "audio/ogg; codecs=opus");
	}

}
