package tr.com.yavuzduran.common;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Encrypts third-party credentials and link secrets at rest (AES-256-GCM), so a database dump alone does not hand
 * out WhatsApp tokens or calendar links. The key comes from {@code APP_SECRETS_KEY}, otherwise it is generated once
 * and kept in the storage volume.
 */
@Component
public class SecretBox {

	private static final Logger log = LoggerFactory.getLogger(SecretBox.class);

	private static final SecureRandom RANDOM = new SecureRandom();

	private static final String PREFIX = "v1:";

	private final SecretKey key;

	public SecretBox(AppProperties properties) {
		String configured = properties.secrets().key();
		byte[] raw = configured != null && !configured.isBlank() ? Base64.getDecoder().decode(configured.strip())
				: fileKey(properties.storageDir().resolve(".secrets-key"));
		if (raw.length != 32) {
			throw new IllegalStateException("APP_SECRETS_KEY must be 32 bytes, base64-encoded");
		}
		key = new SecretKeySpec(raw, "AES");
	}

	public String encrypt(String plain) {
		try {
			byte[] iv = new byte[12];
			RANDOM.nextBytes(iv);
			var cipher = Cipher.getInstance("AES/GCM/NoPadding");
			cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, iv));
			byte[] sealed = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
			return PREFIX + Base64.getEncoder().encodeToString(ByteBuffer.allocate(12 + sealed.length).put(iv).put(sealed).array());
		}
		catch (GeneralSecurityException ex) {
			throw new IllegalStateException("Could not encrypt", ex);
		}
	}

	public String decrypt(String sealed) {
		if (!sealed.startsWith(PREFIX)) {
			throw new IllegalStateException("Unknown secret format");
		}
		try {
			byte[] all = Base64.getDecoder().decode(sealed.substring(PREFIX.length()));
			var cipher = Cipher.getInstance("AES/GCM/NoPadding");
			cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, all, 0, 12));
			return new String(cipher.doFinal(all, 12, all.length - 12), StandardCharsets.UTF_8);
		}
		catch (GeneralSecurityException ex) {
			throw new IllegalStateException("Could not decrypt a stored secret (was APP_SECRETS_KEY changed?)", ex);
		}
	}

	/** A random URL-safe secret of 32 bytes. */
	public static String randomToken() {
		byte[] bytes = new byte[32];
		RANDOM.nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

	public static byte[] sha256(String value) {
		try {
			return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
		}
		catch (GeneralSecurityException ex) {
			throw new IllegalStateException(ex);
		}
	}

	private static byte[] fileKey(Path file) {
		try {
			if (Files.exists(file)) {
				return Base64.getDecoder().decode(Files.readString(file, StandardCharsets.UTF_8).strip());
			}
			byte[] raw = new byte[32];
			RANDOM.nextBytes(raw);
			Files.createDirectories(file.getParent());
			Files.writeString(file, Base64.getEncoder().encodeToString(raw) + "\n", StandardCharsets.UTF_8);
			try {
				Files.setPosixFilePermissions(file, java.nio.file.attribute.PosixFilePermissions.fromString("rw-------"));
			}
			catch (UnsupportedOperationException ex) {
				// not a POSIX file system; the storage volume's own permissions apply
			}
			log.info("Generated the secrets key in {}", file);
			return raw;
		}
		catch (IOException ex) {
			throw new UncheckedIOException("Could not read or create the secrets key", ex);
		}
	}

}
