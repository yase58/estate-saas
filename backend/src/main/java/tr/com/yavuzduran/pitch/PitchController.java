package tr.com.yavuzduran.pitch;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.pitch.dto.PitchResponse;
import tr.com.yavuzduran.pitch.dto.PitchTemplateRequest;
import tr.com.yavuzduran.pitch.dto.PitchTemplateResponse;

@RestController
class PitchController {

	private final PitchService pitches;

	PitchController(PitchService pitches) {
		this.pitches = pitches;
	}

	@GetMapping("/pitch-templates")
	List<PitchTemplateResponse> templates() {
		return pitches.list();
	}

	/** Placeholders a template may use, e.g. {@code {project_name}}. */
	@GetMapping("/pitch-templates/placeholders")
	List<String> placeholders() {
		return PitchRenderer.PLACEHOLDERS;
	}

	@PostMapping("/pitch-templates")
	@ResponseStatus(HttpStatus.CREATED)
	PitchTemplateResponse create(@AuthenticationPrincipal CurrentUser user,
			@Valid @RequestBody PitchTemplateRequest request) {
		return pitches.create(user, request);
	}

	@PutMapping("/pitch-templates/{id}")
	PitchTemplateResponse update(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
			@Valid @RequestBody PitchTemplateRequest request) {
		return pitches.update(user, id, request);
	}

	@DeleteMapping("/pitch-templates/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
		pitches.delete(user, id);
	}

	/** @param templateId the office's first template when omitted */
	@GetMapping("/projects/{id}/pitch")
	PitchResponse pitch(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
			@RequestParam(required = false) UUID templateId) {
		return pitches.render(user, id, templateId);
	}

}
