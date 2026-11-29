package tr.com.yavuzduran.whatsapp;

/** The parts of Meta's Graph API the WhatsApp sync uses (#25). Replaced by a fake in tests. */
public interface WhatsAppGraph {

	/** The number's details; fails with {@link WhatsAppGraphException} when the id or token is wrong. */
	PhoneNumber phoneNumber(String phoneNumberId, String accessToken);

	/** Downloads a media file sent to the number, at most {@code maxBytes}. */
	Media media(String mediaId, String accessToken, long maxBytes);

	record PhoneNumber(String displayPhoneNumber, String verifiedName) {
	}

	record Media(byte[] bytes, String mimeType) {
	}

	class WhatsAppGraphException extends RuntimeException {

		public WhatsAppGraphException(String message) {
			super(message);
		}

	}

}
