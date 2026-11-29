package tr.com.yavuzduran.push;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPublicKeySpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Base64;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import tr.com.yavuzduran.common.AppProperties;

/**
 * The server's VAPID key pair (RFC 8292). Taken from configuration; otherwise generated once and kept in the
 * storage volume, so subscriptions survive restarts.
 */
@Component
class VapidKeys {

	private static final Logger log = LoggerFactory.getLogger(VapidKeys.class);

	static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();

	static final Base64.Decoder B64D = Base64.getUrlDecoder();

	private final ECPublicKey publicKey;

	private final ECPrivateKey privateKey;

	VapidKeys(AppProperties properties) {
		var push = properties.push();
		try {
			if (notBlank(push.vapidPublicKey()) && notBlank(push.vapidPrivateKey())) {
				privateKey = privateKey(B64D.decode(push.vapidPrivateKey().strip()));
				publicKey = publicKey(B64D.decode(push.vapidPublicKey().strip()));
			}
			else {
				Path file = properties.storageDir().resolve(".vapid-keys");
				KeyPair pair = Files.exists(file) ? read(file) : generate(file);
				privateKey = (ECPrivateKey) pair.getPrivate();
				publicKey = (ECPublicKey) pair.getPublic();
			}
		}
		catch (GeneralSecurityException ex) {
			throw new IllegalStateException("Invalid VAPID keys", ex);
		}
	}

	ECPublicKey publicKey() {
		return publicKey;
	}

	ECPrivateKey privateKey() {
		return privateKey;
	}

	/** The application server key the browser subscribes with (base64url, 65 bytes). */
	String publicKeyBase64() {
		return B64.encodeToString(raw(publicKey));
	}

	static ECParameterSpec p256() throws GeneralSecurityException {
		var generator = KeyPairGenerator.getInstance("EC");
		generator.initialize(new ECGenParameterSpec("secp256r1"));
		return ((ECPublicKey) generator.generateKeyPair().getPublic()).getParams();
	}

	/** Uncompressed point: 0x04 || X || Y. */
	static byte[] raw(ECPublicKey key) {
		byte[] out = new byte[65];
		out[0] = 4;
		copy(key.getW().getAffineX(), out, 1);
		copy(key.getW().getAffineY(), out, 33);
		return out;
	}

	static ECPublicKey publicKey(byte[] raw) throws GeneralSecurityException {
		if (raw.length != 65 || raw[0] != 4) {
			throw new GeneralSecurityException("Not an uncompressed P-256 point");
		}
		var point = new ECPoint(new BigInteger(1, java.util.Arrays.copyOfRange(raw, 1, 33)),
				new BigInteger(1, java.util.Arrays.copyOfRange(raw, 33, 65)));
		return (ECPublicKey) KeyFactory.getInstance("EC").generatePublic(new ECPublicKeySpec(point, p256()));
	}

	private static ECPrivateKey privateKey(byte[] pkcs8) throws GeneralSecurityException {
		return (ECPrivateKey) KeyFactory.getInstance("EC").generatePrivate(new PKCS8EncodedKeySpec(pkcs8));
	}

	private static void copy(BigInteger value, byte[] out, int offset) {
		byte[] bytes = value.toByteArray();
		int start = Math.max(0, bytes.length - 32);
		int length = bytes.length - start;
		System.arraycopy(bytes, start, out, offset + 32 - length, length);
	}

	private static KeyPair generate(Path file) throws GeneralSecurityException {
		var generator = KeyPairGenerator.getInstance("EC");
		generator.initialize(new ECGenParameterSpec("secp256r1"));
		KeyPair pair = generator.generateKeyPair();
		String content = B64.encodeToString(pair.getPrivate().getEncoded()) + "\n"
				+ B64.encodeToString(raw((ECPublicKey) pair.getPublic())) + "\n";
		try {
			Files.createDirectories(file.getParent());
			Files.writeString(file, content, StandardCharsets.UTF_8);
			try {
				Files.setPosixFilePermissions(file, java.nio.file.attribute.PosixFilePermissions.fromString("rw-------"));
			}
			catch (UnsupportedOperationException ex) {
				// not a POSIX file system; the storage volume's own permissions apply
			}
		}
		catch (IOException ex) {
			throw new UncheckedIOException("Could not store VAPID keys", ex);
		}
		log.info("Generated VAPID keys for Web Push in {}", file);
		return pair;
	}

	private static KeyPair read(Path file) throws GeneralSecurityException {
		try {
			var lines = Files.readAllLines(file, StandardCharsets.UTF_8);
			return new KeyPair(publicKey(B64D.decode(lines.get(1).strip())), privateKey(B64D.decode(lines.get(0).strip())));
		}
		catch (IOException ex) {
			throw new UncheckedIOException("Could not read VAPID keys", ex);
		}
	}

	private static boolean notBlank(String s) {
		return s != null && !s.isBlank();
	}

}
