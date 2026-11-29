package tr.com.yavuzduran.push;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.Signature;
import java.time.Duration;
import java.time.Instant;

import org.springframework.stereotype.Component;

import tr.com.yavuzduran.common.AppProperties;

/** Sends one encrypted message to a push service endpoint, signed with VAPID (RFC 8292). */
@Component
class WebPushSender {

	enum Outcome {
		SENT, GONE, FAILED
	}

	private final VapidKeys keys;

	private final String subject;

	private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

	WebPushSender(VapidKeys keys, AppProperties properties) {
		this.keys = keys;
		this.subject = properties.push().subject();
	}

	/** Push services of the browsers that can install the PWA; the server never posts anywhere else. */
	static boolean knownPushService(String endpoint) {
		try {
			URI uri = URI.create(endpoint);
			String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(java.util.Locale.ROOT);
			return "https".equals(uri.getScheme()) && uri.getPort() == -1 && uri.getUserInfo() == null
					&& (host.equals("fcm.googleapis.com") || host.equals("updates.push.services.mozilla.com")
							|| host.endsWith(".push.apple.com") || host.endsWith(".notify.windows.com"));
		}
		catch (IllegalArgumentException ex) {
			return false;
		}
	}

	Outcome send(String endpoint, String p256dh, String auth, String json) {
		try {
			URI uri = URI.create(endpoint);
			if (!knownPushService(endpoint)) {
				return Outcome.GONE;
			}
			byte[] body = WebPushCrypto.encrypt(json.getBytes(StandardCharsets.UTF_8), VapidKeys.B64D.decode(p256dh),
					VapidKeys.B64D.decode(auth));
			var request = HttpRequest.newBuilder(uri)
				.timeout(Duration.ofSeconds(8))
				.header("TTL", "43200")
				.header("Urgency", "normal")
				.header("Content-Encoding", "aes128gcm")
				.header("Content-Type", "application/octet-stream")
				.header("Authorization", "vapid t=" + jwt(uri.getScheme() + "://" + uri.getAuthority()) + ", k="
						+ keys.publicKeyBase64())
				.POST(HttpRequest.BodyPublishers.ofByteArray(body))
				.build();
			int status = http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
			if (status == 404 || status == 410) {
				return Outcome.GONE;
			}
			return status >= 200 && status < 300 ? Outcome.SENT : Outcome.FAILED;
		}
		catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
			return Outcome.FAILED;
		}
		catch (GeneralSecurityException | IllegalArgumentException ex) {
			// keys the browser sent that are not valid: the subscription is useless
			return Outcome.GONE;
		}
		catch (java.io.IOException ex) {
			return Outcome.FAILED;
		}
	}

	/** ES256 JWT for the push service's origin, valid for 12 hours. */
	String jwt(String audience) throws GeneralSecurityException {
		String header = VapidKeys.B64.encodeToString("{\"typ\":\"JWT\",\"alg\":\"ES256\"}".getBytes(StandardCharsets.UTF_8));
		long exp = Instant.now().plus(Duration.ofHours(12)).getEpochSecond();
		String claims = VapidKeys.B64.encodeToString(("{\"aud\":\"" + audience + "\",\"exp\":" + exp + ",\"sub\":\""
				+ subject.replace("\"", "") + "\"}").getBytes(StandardCharsets.UTF_8));
		var signer = Signature.getInstance("SHA256withECDSAinP1363Format");
		signer.initSign(keys.privateKey());
		signer.update((header + "." + claims).getBytes(StandardCharsets.US_ASCII));
		return header + "." + claims + "." + VapidKeys.B64.encodeToString(signer.sign());
	}

}
