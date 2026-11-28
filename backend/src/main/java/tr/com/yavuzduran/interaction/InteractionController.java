package tr.com.yavuzduran.interaction;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.interaction.dto.InteractionRequest;
import tr.com.yavuzduran.interaction.dto.InteractionResponse;
import tr.com.yavuzduran.interaction.dto.InteractionUpdateRequest;

@RestController
@RequestMapping("/customers/{customerId}/interactions")
class InteractionController {

	private final InteractionService interactions;

	private final VoiceNoteService voiceNotes;

	InteractionController(InteractionService interactions, VoiceNoteService voiceNotes) {
		this.interactions = interactions;
		this.voiceNotes = voiceNotes;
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

	/** Uploads a recording (multipart field {@code audio}); it is transcribed in the background. */
	@PostMapping(path = "/voice", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	InteractionResponse uploadVoice(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID customerId,
			@RequestPart("audio") MultipartFile audio) throws IOException {
		try (var in = audio.getInputStream()) {
			var note = voiceNotes.upload(user, customerId, audio.getContentType(), audio.getSize(), in);
			return interactions.response(note);
		}
	}

	@PostMapping("/{id}/retry")
	InteractionResponse retry(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID customerId,
			@PathVariable UUID id) {
		return interactions.response(voiceNotes.retry(user, customerId, id));
	}

	/** The original recording; supports HTTP range requests so the player can seek. */
	@GetMapping("/{id}/audio")
	ResponseEntity<Resource> audio(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID customerId,
			@PathVariable UUID id) {
		var audio = voiceNotes.audio(user, customerId, id);
		return ResponseEntity.ok()
			.contentType(MediaType.parseMediaType(audio.contentType()))
			.cacheControl(CacheControl.noStore())
			.body(new FileSystemResource(audio.file()));
	}

	@PutMapping("/{id}")
	InteractionResponse correct(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID customerId,
			@PathVariable UUID id, @Valid @RequestBody InteractionUpdateRequest request) {
		return interactions.correct(user, customerId, id, request.body());
	}

}
