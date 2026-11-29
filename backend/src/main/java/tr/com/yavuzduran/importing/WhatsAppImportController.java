package tr.com.yavuzduran.importing;

import java.io.IOException;
import java.util.UUID;

import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.importing.dto.WhatsAppImportResponse;
import tr.com.yavuzduran.importing.dto.WhatsAppPreviewResponse;

@RestController
@RequestMapping("/imports/whatsapp")
class WhatsAppImportController {

	private static final long MAX_FILE = 50L * 1024 * 1024;

	private final WhatsAppImportService imports;

	WhatsAppImportController(WhatsAppImportService imports) {
		this.imports = imports;
	}

	/** Reads a chat export ({@code .txt} or {@code .zip}, multipart field {@code file}) and suggests customers. */
	@PostMapping(path = "/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	WhatsAppPreviewResponse preview(@AuthenticationPrincipal CurrentUser user, @RequestPart("file") MultipartFile file)
			throws IOException {
		try (var in = file.getInputStream()) {
			return imports.preview(user, file.getOriginalFilename(), ContactParser.read(in, MAX_FILE));
		}
	}

	/** Adds the chat to the customer's history; the same file again adds nothing twice. */
	@PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	WhatsAppImportResponse importChat(@AuthenticationPrincipal CurrentUser user, @RequestPart("file") MultipartFile file,
			@RequestParam UUID customerId, @RequestParam(defaultValue = "true") boolean transcribeVoice)
			throws IOException {
		try (var in = file.getInputStream()) {
			return imports.importChat(user, customerId, file.getOriginalFilename(), ContactParser.read(in, MAX_FILE),
					transcribeVoice);
		}
	}

}
