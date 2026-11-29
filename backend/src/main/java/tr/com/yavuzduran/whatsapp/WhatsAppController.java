package tr.com.yavuzduran.whatsapp;

import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.whatsapp.dto.WhatsAppConnectRequest;
import tr.com.yavuzduran.whatsapp.dto.WhatsAppConnectionResponse;

@RestController
class WhatsAppController {

	/** Meta's payloads are small; anything far larger is not a webhook. */
	private static final int MAX_WEBHOOK_BYTES = 1024 * 1024;

	private final WhatsAppService whatsapp;

	private final WhatsAppWebhookService webhooks;

	WhatsAppController(WhatsAppService whatsapp, WhatsAppWebhookService webhooks) {
		this.whatsapp = whatsapp;
		this.webhooks = webhooks;
	}

	@GetMapping("/whatsapp/connection")
	WhatsAppConnectionResponse connection(@AuthenticationPrincipal CurrentUser me) {
		return whatsapp.get(me);
	}

	@PutMapping("/whatsapp/connection")
	WhatsAppConnectionResponse connect(@AuthenticationPrincipal CurrentUser me,
			@Valid @RequestBody WhatsAppConnectRequest request) {
		return whatsapp.connect(me, request);
	}

	@DeleteMapping("/whatsapp/connection")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void disconnect(@AuthenticationPrincipal CurrentUser me) {
		whatsapp.disconnect(me);
	}

	/** Meta's subscription check (no login; SecurityConfig). */
	@GetMapping(value = "/whatsapp/webhook/{id}", produces = MediaType.TEXT_PLAIN_VALUE)
	ResponseEntity<String> verify(@PathVariable UUID id, @RequestParam(name = "hub.mode", required = false) String mode,
			@RequestParam(name = "hub.verify_token", required = false) String token,
			@RequestParam(name = "hub.challenge", required = false) String challenge) {
		return webhooks.verify(id, mode, token, challenge)
			.map(ResponseEntity::ok)
			.orElseGet(() -> ResponseEntity.status(HttpStatus.FORBIDDEN).build());
	}

	/** Message notifications from Meta (no login; the signature is checked against the connection's app secret). */
	@PostMapping("/whatsapp/webhook/{id}")
	ResponseEntity<Void> receive(@PathVariable UUID id, jakarta.servlet.http.HttpServletRequest request,
			@RequestHeader(name = "X-Hub-Signature-256", required = false) String signature) throws java.io.IOException {
		// read at most the limit, before anything else: the endpoint has no login
		if (request.getContentLengthLong() > MAX_WEBHOOK_BYTES) {
			return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).build();
		}
		byte[] body = request.getInputStream().readNBytes(MAX_WEBHOOK_BYTES + 1);
		if (body.length == 0 || body.length > MAX_WEBHOOK_BYTES) {
			return ResponseEntity.status(body.length == 0 ? HttpStatus.BAD_REQUEST : HttpStatus.PAYLOAD_TOO_LARGE).build();
		}
		return switch (webhooks.receive(id, body, signature)) {
			case OK -> ResponseEntity.ok().build();
			case UNKNOWN -> ResponseEntity.notFound().build();
			case BAD_SIGNATURE -> ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
		};
	}

}
