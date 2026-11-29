package tr.com.yavuzduran.common;

import java.nio.file.Path;
import java.time.Duration;
import java.time.ZoneId;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Application settings under the {@code app.*} prefix. */
@ConfigurationProperties("app")
public record AppProperties(
		@DefaultValue("Europe/Istanbul") ZoneId timezone,
		@DefaultValue("TR") String defaultRegion,
		@DefaultValue("./storage") Path storageDir,
		@DefaultValue Auth auth,
		@DefaultValue Bootstrap bootstrap,
		@DefaultValue("90") int audioRetentionDays,
		@DefaultValue Push push,
		@DefaultValue Secrets secrets,
		@DefaultValue WhatsApp whatsapp) {

	/**
	 * Encryption of stored third-party credentials (WhatsApp tokens, calendar feed links).
	 *
	 * @param key base64, 32 bytes (AES-256); without it a key is generated once and kept in the storage directory
	 */
	public record Secrets(String key) {
	}

	/** WhatsApp Business Cloud API (#25). @param graphUrl Graph API base, versioned */
	public record WhatsApp(@DefaultValue("https://graph.facebook.com/v23.0") String graphUrl) {
	}

	/**
	 * Web Push (#18). Without keys, a VAPID key pair is generated once and kept in the storage directory.
	 *
	 * @param vapidPublicKey  base64url, uncompressed P-256 point (65 bytes)
	 * @param vapidPrivateKey base64url, PKCS#8
	 * @param subject         contact for push services, e.g. {@code mailto:ops@example.com}
	 */
	public record Push(String vapidPublicKey, String vapidPrivateKey,
			@DefaultValue("mailto:noreply@example.com") String subject) {
	}

	/**
	 * @param jwtSecret       Base64-encoded HMAC secret, at least 256 bits
	 * @param cookieSecure    adds the {@code Secure} attribute to auth cookies (off only for plain-http dev)
	 */
	public record Auth(
			String jwtSecret,
			@DefaultValue("10m") Duration accessTokenTtl,
			@DefaultValue("30d") Duration refreshTokenTtl,
			@DefaultValue("true") boolean cookieSecure) {
	}

	/** First office and its admin, created on start-up when the database has no tenant yet. */
	/**
	 * @param platformAdminEmail the platform operator (SUPER_ADMIN, #15), created in the founding office when missing
	 */
	public record Bootstrap(String officeName, String adminEmail, String adminPassword,
			@DefaultValue("Ofis Yöneticisi") String adminName, String platformAdminEmail, String platformAdminPassword,
			@DefaultValue("Platform Yöneticisi") String platformAdminName) {
	}

}
