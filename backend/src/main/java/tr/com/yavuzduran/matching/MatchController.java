package tr.com.yavuzduran.matching;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.matching.dto.MatchResponse;
import tr.com.yavuzduran.matching.dto.MatchStatusRequest;

@RestController
@RequestMapping("/matches")
class MatchController {

	private final MatchingService matching;

	MatchController(MatchingService matching) {
		this.matching = matching;
	}

	/**
	 * Matches of inquiries the caller may see, best first.
	 *
	 * @param q      part of the customer's name or the listing title
	 * @param agent  only for office admins: matches of one agent's customers
	 * @param status without it, dismissed matches are left out
	 */
	@GetMapping
	List<MatchResponse> list(@AuthenticationPrincipal CurrentUser user, @RequestParam(required = false) String q,
			@RequestParam(required = false) UUID customerId, @RequestParam(required = false) UUID agent,
			@RequestParam(required = false) UUID inquiryId, @RequestParam(required = false) UUID listingId,
			@RequestParam(required = false) @Min(0) @Max(100) Integer minScore,
			@RequestParam(required = false) MatchStatus status) {
		return matching.list(user, new MatchFilter(q, customerId, agent, inquiryId, listingId, minScore, status));
	}

	@PutMapping("/{id}/status")
	MatchResponse changeStatus(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
			@Valid @RequestBody MatchStatusRequest request) {
		return matching.changeStatus(user, id, request.status());
	}

}
