package tr.com.yavuzduran.push;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;

/** The browser side of RFC 8291, written out separately, must read what the server encrypts. */
class WebPushCryptoTest {

	@Test
	void aBrowserDecryptsTheMessage() throws Exception {
		var generator = KeyPairGenerator.getInstance("EC");
		generator.initialize(new ECGenParameterSpec("secp256r1"));
		var browser = generator.generateKeyPair();
		byte[] uaPublic = VapidKeys.raw((ECPublicKey) browser.getPublic());
		byte[] auth = new byte[16];
		new SecureRandom().nextBytes(auth);
		String message = "{\"title\":\"Günaydın\",\"body\":\"3 görev bugün\"}";

		byte[] body = WebPushCrypto.encrypt(message.getBytes(StandardCharsets.UTF_8), uaPublic, auth);

		var in = ByteBuffer.wrap(body);
		byte[] salt = new byte[16];
		in.get(salt);
		assertThat(in.getInt()).isEqualTo(4096);
		byte[] asPublic = new byte[in.get()];
		in.get(asPublic);
		byte[] record = new byte[in.remaining()];
		in.get(record);

		var agreement = KeyAgreement.getInstance("ECDH");
		agreement.init(browser.getPrivate());
		agreement.doPhase(VapidKeys.publicKey(asPublic), true);
		byte[] keyInfo = WebPushCrypto.concat("WebPush: info".getBytes(StandardCharsets.US_ASCII), new byte[] { 0 },
				uaPublic, asPublic);
		byte[] ikm = WebPushCrypto.hkdf(auth, agreement.generateSecret(), keyInfo, 32);
		byte[] cek = WebPushCrypto.hkdf(salt, ikm,
				"Content-Encoding: aes128gcm\0".getBytes(StandardCharsets.US_ASCII), 16);
		byte[] nonce = WebPushCrypto.hkdf(salt, ikm, "Content-Encoding: nonce\0".getBytes(StandardCharsets.US_ASCII),
				12);
		var cipher = Cipher.getInstance("AES/GCM/NoPadding");
		cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(cek, "AES"), new GCMParameterSpec(128, nonce));
		byte[] padded = cipher.doFinal(record);

		assertThat(padded[padded.length - 1]).isEqualTo((byte) 2);
		assertThat(new String(Arrays.copyOf(padded, padded.length - 1), StandardCharsets.UTF_8)).isEqualTo(message);
	}

}
