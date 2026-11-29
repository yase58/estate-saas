package tr.com.yavuzduran.push;

import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.push.dto.PushStatusResponse;
import tr.com.yavuzduran.push.dto.PushSubscriptionRequest;

/** Web Push to the PWA (#18): a user's browsers subscribe; features send short notices to a user. */
@Service
public class PushService {

	private static final Logger log = LoggerFactory.getLogger(PushService.class);

	private final PushSubscriptionRepository subscriptions;

	private final WebPushSender sender;

	private final VapidKeys keys;

	PushService(PushSubscriptionRepository subscriptions, WebPushSender sender, VapidKeys keys) {
		this.subscriptions = subscriptions;
		this.sender = sender;
		this.keys = keys;
	}

	@Transactional(readOnly = true)
	public PushStatusResponse status(CurrentUser user) {
		return new PushStatusResponse(keys.publicKeyBase64(), subscriptions.findByUserId(user.userId()).size());
	}

	/** A browser endpoint belongs to whoever subscribed last on it (shared office tablets change hands). */
	@Transactional
	public PushStatusResponse subscribe(CurrentUser user, PushSubscriptionRequest request) {
		subscriptions.findByEndpoint(request.endpoint())
			.ifPresentOrElse(s -> s.renew(user.userId(), request.p256dh(), request.auth()),
					() -> subscriptions.save(new PushSubscription(user.userId(), request.endpoint(), request.p256dh(),
							request.auth())));
		return status(user);
	}

	@Transactional
	public PushStatusResponse unsubscribe(CurrentUser user, String endpoint) {
		subscriptions.findByEndpoint(endpoint)
			.filter(s -> s.getUserId().equals(user.userId()))
			.ifPresent(subscriptions::delete);
		return status(user);
	}

	public boolean hasDevices(UUID userId) {
		return !subscriptions.findByUserId(userId).isEmpty();
	}

	/**
	 * Sends to every browser of a user in the current office; returns how many got it. Must run in the user's
	 * tenant. Dead subscriptions are removed.
	 */
	@Transactional
	public int notify(UUID userId, String title, String body, String url) {
		String json = "{\"title\":" + quote(title) + ",\"body\":" + quote(body) + ",\"url\":" + quote(url) + "}";
		int sent = 0;
		for (var s : subscriptions.findByUserId(userId)) {
			switch (sender.send(s.getEndpoint(), s.getP256dh(), s.getAuth(), json)) {
				case SENT -> sent++;
				case GONE -> subscriptions.delete(s);
				case FAILED -> log.info("Push to a browser of user {} failed; kept for the next try", userId);
			}
		}
		return sent;
	}

	static String quote(String s) {
		var out = new StringBuilder("\"");
		for (char c : s.toCharArray()) {
			switch (c) {
				case '"' -> out.append("\\\"");
				case '\\' -> out.append("\\\\");
				case '\n' -> out.append("\\n");
				default -> {
					if (c < 0x20) {
						out.append(String.format("\\u%04x", (int) c));
					}
					else {
						out.append(c);
					}
				}
			}
		}
		return out.append('"').toString();
	}

}
