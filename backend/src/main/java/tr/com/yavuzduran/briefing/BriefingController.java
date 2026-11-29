package tr.com.yavuzduran.briefing;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.briefing.dto.BriefingResponse;

@RestController
class BriefingController {

	private final BriefingService briefings;

	BriefingController(BriefingService briefings) {
		this.briefings = briefings;
	}

	/** Today's summary for the caller (#18). */
	@GetMapping("/briefing")
	BriefingResponse briefing(@AuthenticationPrincipal CurrentUser user) {
		return briefings.briefing(user);
	}

}
