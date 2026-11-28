package tr.com.yavuzduran.interaction;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.interaction.dto.InteractionRequest;
import tr.com.yavuzduran.interaction.dto.InteractionResponse;
import tr.com.yavuzduran.interaction.dto.InteractionUpdateRequest;

@RestController
@RequestMapping("/customers/{customerId}/interactions")
class InteractionController {

	private final InteractionService interactions;

	InteractionController(InteractionService interactions) {
		this.interactions = interactions;
	}

	@GetMapping
	List<InteractionResponse> list(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID customerId) {
		return interactions.list(user, customerId);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	InteractionResponse add(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID customerId,
			@Valid @RequestBody InteractionRequest request) {
		return interactions.add(user, customerId, request.source(), request.body(), request.occurredAt());
	}

	@PutMapping("/{id}")
	InteractionResponse correct(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID customerId,
			@PathVariable UUID id, @Valid @RequestBody InteractionUpdateRequest request) {
		return interactions.correct(user, customerId, id, request.body());
	}

}
