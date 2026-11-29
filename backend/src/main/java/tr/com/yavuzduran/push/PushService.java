package tr.com.yavuzduran.push;

import java.time.Instant;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.common.BadRequestException;
import tr.com.yavuzduran.push.dto.PushStatusResponse;
import tr.com.yavuzduran.push.dto.PushSubscriptionRequest;

/** Web Push to the PWA (#18): a user's browsers subscribe; features send short notices to a user. */
@Service
public class PushService {

	private static final Logger log = LoggerFactory.getLogger(PushService.class);

	private final PushSubscriptionRepository subscriptions;

	private final WebPushSender sender;

	private final VapidKeys keys;

	static final int MAX_DEVICES = 5;

	private final org.springframework.jdbc.core.JdbcTemplate jdbc;

	private final org.springframework.transaction.support.TransactionTemplate tx;

	private final java.util.Map<UUID, Instant> lastTest = new java.util.concurrent.ConcurrentHashMap<>();

	PushService(PushSubscriptionRepository subscriptions, WebPushSender sender, VapidKeys keys,
			org.springframework.jdbc.core.JdbcTemplate jdbc,
			org.springframework.transaction.support.TransactionTemplate tx) {
		this.jdbc = jdbc;
		this.tx = tx;
		this.subscriptions = subscriptions;
		this.sender = sender;
		this.keys = keys;
	}

	@Transactional(readOnly = true)
	public PushStatusResponse status(CurrentUser user) {
		return new PushStatusResponse(keys.publicKeyBase64(), subscriptions.findByUserId(user.userId()).size());
	}

	/** A browser endpoint belongs to whoever subscribed last on it, in any office (V21). */
	@Transactional
	public PushStatusResponse subscribe(CurrentUser user, PushSubscriptionRequest request) {
		if (!WebPushSender.knownPushService(request.endpoint())) {
			throw new BadRequestException("Bu tarayıcının bildirim servisi desteklenmiyor");
		}
		jdbc.queryForList("select app_claim_push_endpoint(?)", request.endpoint());
		subscriptions.findByEndpoint(request.endpoint())
			.ifPresentOrElse(s -> s.renew(user.userId(), request.p256dh(), request.auth()),
					() -> subscriptions.save(new PushSubscription(user.userId(), request.endpoint(), request.p256dh(),
							request.auth())));
		// a handful of devices per user; the oldest goes
		var mine = subscriptions.findByUserIdOrderByCreatedAtDesc(user.userId());
		mine.stream().skip(MAX_DEVICES).forEach(subscriptions::delete);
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
		return tx.execute(s -> !subscriptions.findByUserId(userId).isEmpty());
	}

	/** At most one test notice a minute per user. */
	public void test(CurrentUser user) {
		Instant now = Instant.now();
		Instant last = lastTest.get(user.userId());
		if (last != null && last.isAfter(now.minusSeconds(60))) {
			return;
		}
		lastTest.put(user.userId(), now);
		notify(user.userId(), "Bildirimler açık", "Sabah özetiniz her gün 08:00'de gelir.", "/tasks");
	}

	/**
	 * Sends to every browser of a user in the current office; returns how many got it. Must run in the user's
	 * tenant. The HTTP calls run outside any transaction; dead subscriptions are removed afterwards.
	 */
	public int notify(UUID userId, String title, String body, String url) {
		String json = "{\"title\":" + quote(title) + ",\"body\":" + quote(body) + ",\"url\":" + quote(url) + "}";
		var targets = tx.execute(s -> subscriptions.findByUserId(userId)
			.stream()
			.map(p -> new Target(p.getId(), p.getEndpoint(), p.getP256dh(), p.getAuth()))
			.toList());
		int sent = 0;
		var gone = new java.util.ArrayList<UUID>();
		for (var t : targets) {
			switch (sender.send(t.endpoint(), t.p256dh(), t.auth(), json)) {
				case SENT -> sent++;
				case GONE -> gone.add(t.id());
				case FAILED -> log.info("Push to a browser of user {} failed; kept for the next try", userId);
			}
		}
		if (!gone.isEmpty()) {
			tx.executeWithoutResult(s -> subscriptions.deleteAllById(gone));
		}
		return sent;
	}

	private record Target(UUID id, String endpoint, String p256dh, String auth) {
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
