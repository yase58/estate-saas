package tr.com.yavuzduran.reporting;

import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.reporting.dto.AnalyticsResponse;

@RestController
class AnalyticsController {

	private final AnalyticsService analytics;

	AnalyticsController(AnalyticsService analytics) {
		this.analytics = analytics;
	}

	/** Reports; {@code agentUserId} narrows an admin's view to one agent and is ignored for agents (#19). */
	@GetMapping("/analytics")
	AnalyticsResponse analytics(@AuthenticationPrincipal CurrentUser user,
			@RequestParam(required = false) UUID agentUserId) {
		return analytics.analytics(user, agentUserId);
	}

}
