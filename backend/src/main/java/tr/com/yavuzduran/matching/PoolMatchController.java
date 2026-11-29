package tr.com.yavuzduran.matching;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.matching.dto.MatchStatusRequest;
import tr.com.yavuzduran.matching.dto.PoolMatchResponse;

/** The caller's inquiries matching other offices' pooled listings (#16). */
@RestController
@RequestMapping("/pool/matches")
class PoolMatchController {

	private final PoolMatchingService pool;

	PoolMatchController(PoolMatchingService pool) {
		this.pool = pool;
	}

	@GetMapping
	List<PoolMatchResponse> list(@AuthenticationPrincipal CurrentUser user,
			@RequestParam(required = false) UUID inquiryId) {
		return pool.list(user, inquiryId);
	}

	@PutMapping("/{id}/status")
	PoolMatchResponse changeStatus(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
			@Valid @RequestBody MatchStatusRequest request) {
		return pool.changeStatus(user, id, request.status());
	}

}
