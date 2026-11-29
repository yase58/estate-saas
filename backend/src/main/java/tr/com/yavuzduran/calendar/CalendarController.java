package tr.com.yavuzduran.calendar;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.calendar.dto.CalendarFeedResponse;

@RestController
@RequestMapping("/calendar")
class CalendarController {

	private static final MediaType TEXT_CALENDAR = new MediaType("text", "calendar", java.nio.charset.StandardCharsets.UTF_8);

	private final CalendarService calendar;

	CalendarController(CalendarService calendar) {
		this.calendar = calendar;
	}

	@GetMapping("/feed")
	CalendarFeedResponse feed(@AuthenticationPrincipal CurrentUser me) {
		return calendar.get(me);
	}

	@PostMapping("/feed")
	CalendarFeedResponse renew(@AuthenticationPrincipal CurrentUser me) {
		return calendar.renew(me);
	}

	@DeleteMapping("/feed")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void revoke(@AuthenticationPrincipal CurrentUser me) {
		calendar.revoke(me);
	}

	/** Polled by calendar apps without a login; the secret in the path is the credential (SecurityConfig). */
	@GetMapping("/ics/{file}")
	ResponseEntity<String> ics(@PathVariable String file, HttpServletRequest request) {
		String token = file.endsWith(".ics") ? file.substring(0, file.length() - 4) : file;
		String appUrl = ServletUriComponentsBuilder.fromContextPath(request).replacePath(null).build().toUriString();
		return calendar.render(token, appUrl)
			.map(body -> ResponseEntity.ok()
				.contentType(TEXT_CALENDAR)
				.cacheControl(CacheControl.noStore())
				.header("Referrer-Policy", "no-referrer")
				.body(body))
			.orElseGet(() -> ResponseEntity.notFound().build());
	}

}
