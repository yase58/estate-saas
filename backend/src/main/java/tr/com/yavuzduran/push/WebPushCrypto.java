package tr.com.yavuzduran.push;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Message encryption for Web Push, RFC 8291 ({@code aes128gcm}, RFC 8188), with JDK crypto only. */
final class WebPushCrypto {

	private static final SecureRandom RANDOM = new SecureRandom();

	private static final int RECORD_SIZE = 4096;

	private WebPushCrypto() {
	}

	/**
	 * @param uaPublic the subscription's {@code p256dh} (65 bytes)
	 * @param authSecret the subscription's {@code auth} (16 bytes)
	 * @return the request body: header (salt, record size, sender key) and the encrypted record
	 */
	static byte[] encrypt(byte[] plaintext, byte[] uaPublic, byte[] authSecret) throws GeneralSecurityException {
		var generator = KeyPairGenerator.getInstance("EC");
		generator.initialize(new ECGenParameterSpec("secp256r1"));
		var ephemeral = generator.generateKeyPair();
		byte[] asPublic = VapidKeys.raw((ECPublicKey) ephemeral.getPublic());
		byte[] salt = new byte[16];
		RANDOM.nextBytes(salt);

		var agreement = KeyAgreement.getInstance("ECDH");
		agreement.init(ephemeral.getPrivate());
		agreement.doPhase(VapidKeys.publicKey(uaPublic), true);
		byte[] ecdhSecret = agreement.generateSecret();

		byte[] keyInfo = concat("WebPush: info".getBytes(StandardCharsets.US_ASCII), new byte[] { 0 }, uaPublic, asPublic);
		byte[] ikm = hkdf(authSecret, ecdhSecret, keyInfo, 32);
		byte[] cek = hkdf(salt, ikm, concat("Content-Encoding: aes128gcm".getBytes(StandardCharsets.US_ASCII), new byte[] { 0 }), 16);
		byte[] nonce = hkdf(salt, ikm, concat("Content-Encoding: nonce".getBytes(StandardCharsets.US_ASCII), new byte[] { 0 }), 12);

		// the whole body (86-byte header, content, delimiter, 16-byte tag) must fit in 4096 bytes
		if (plaintext.length > 3993) {
			throw new GeneralSecurityException("Push message too long");
		}
		// a single (last) record: content followed by the 0x02 delimiter, no padding
		byte[] padded = Arrays.copyOf(plaintext, plaintext.length + 1);
		padded[plaintext.length] = 2;
		var cipher = Cipher.getInstance("AES/GCM/NoPadding");
		cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(cek, "AES"), new GCMParameterSpec(128, nonce));
		byte[] record = cipher.doFinal(padded);

		return ByteBuffer.allocate(16 + 4 + 1 + asPublic.length + record.length)
			.put(salt)
			.putInt(RECORD_SIZE)
			.put((byte) asPublic.length)
			.put(asPublic)
			.put(record)
			.array();
	}

	/** HKDF-SHA256 (RFC 5869) for outputs up to 32 bytes: one expand round. */
	static byte[] hkdf(byte[] salt, byte[] ikm, byte[] info, int length) throws GeneralSecurityException {
		byte[] prk = hmac(salt, ikm);
		return Arrays.copyOf(hmac(prk, concat(info, new byte[] { 1 })), length);
	}

	private static byte[] hmac(byte[] key, byte[] data) throws GeneralSecurityException {
		var mac = Mac.getInstance("HmacSHA256");
		mac.init(new SecretKeySpec(key, "HmacSHA256"));
		return mac.doFinal(data);
	}

	static byte[] concat(byte[]... parts) {
		int length = 0;
		for (byte[] p : parts) {
			length += p.length;
		}
		var buffer = ByteBuffer.allocate(length);
		for (byte[] p : parts) {
			buffer.put(p);
		}
		return buffer.array();
	}

}
