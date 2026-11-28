package tr.com.yavuzduran.voice;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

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
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.voice.dto.VoiceNoteResponse;

/** Spoken descriptions under {@code /projects|listings|inquiries/{id}/voice-notes}. */
@RestController
class VoiceNoteController {

	private static final String BASE = "/{subject:projects|listings|inquiries}/{subjectId}/voice-notes";

	private final SubjectVoiceNoteService voiceNotes;

	VoiceNoteController(SubjectVoiceNoteService voiceNotes) {
		this.voiceNotes = voiceNotes;
	}

	@GetMapping(BASE)
	List<VoiceNoteResponse> list(@AuthenticationPrincipal CurrentUser user, @PathVariable String subject,
			@PathVariable UUID subjectId) {
		return voiceNotes.list(user, SubjectType.fromPath(subject), subjectId);
	}

	/** Uploads a recording (multipart field {@code audio}); it is transcribed in the background. */
	@PostMapping(path = BASE, consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	VoiceNoteResponse upload(@AuthenticationPrincipal CurrentUser user, @PathVariable String subject,
			@PathVariable UUID subjectId, @RequestPart("audio") MultipartFile audio) throws IOException {
		try (var in = audio.getInputStream()) {
			return voiceNotes.upload(user, SubjectType.fromPath(subject), subjectId, audio.getContentType(),
					audio.getSize(), in);
		}
	}

	@PostMapping(BASE + "/{id}/retry")
	VoiceNoteResponse retry(@AuthenticationPrincipal CurrentUser user, @PathVariable String subject,
			@PathVariable UUID subjectId, @PathVariable UUID id) {
		return voiceNotes.retry(user, SubjectType.fromPath(subject), subjectId, id);
	}

	@GetMapping(BASE + "/{id}/audio")
	ResponseEntity<Resource> audio(@AuthenticationPrincipal CurrentUser user, @PathVariable String subject,
			@PathVariable UUID subjectId, @PathVariable UUID id) {
		var audio = voiceNotes.audio(user, SubjectType.fromPath(subject), subjectId, id);
		return ResponseEntity.ok()
			.contentType(MediaType.parseMediaType(audio.contentType()))
			.cacheControl(CacheControl.noStore())
			.body(new FileSystemResource(audio.file()));
	}

}
