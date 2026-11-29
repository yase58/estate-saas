package tr.com.yavuzduran.push;

import jakarta.validation.Valid;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.push.dto.PushStatusResponse;
import tr.com.yavuzduran.push.dto.PushSubscriptionRequest;

/** The caller's push subscriptions (#18). */
@RestController
@RequestMapping("/push")
class PushController {

	private final PushService push;

	PushController(PushService push) {
		this.push = push;
	}

	@GetMapping
	PushStatusResponse status(@AuthenticationPrincipal CurrentUser user) {
		return push.status(user);
	}

	@PostMapping("/subscriptions")
	PushStatusResponse subscribe(@AuthenticationPrincipal CurrentUser user,
			@Valid @RequestBody PushSubscriptionRequest request) {
		return push.subscribe(user, request);
	}

	@DeleteMapping("/subscriptions")
	PushStatusResponse unsubscribe(@AuthenticationPrincipal CurrentUser user, @RequestParam String endpoint) {
		return push.unsubscribe(user, endpoint);
	}

	/** Sends a test notice to the caller's own browsers. */
	@PostMapping("/test")
	PushStatusResponse test(@AuthenticationPrincipal CurrentUser user) {
		push.notify(user.userId(), "Bildirimler açık", "Sabah özetiniz her gün 08:00'de gelir.", "/tasks");
		return push.status(user);
	}

}
