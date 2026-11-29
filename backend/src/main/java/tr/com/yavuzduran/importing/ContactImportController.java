package tr.com.yavuzduran.importing;

import java.io.IOException;
import java.util.List;

import jakarta.validation.Valid;

import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.importing.dto.ContactImportRequest;
import tr.com.yavuzduran.importing.dto.ContactImportResponse;
import tr.com.yavuzduran.importing.dto.ContactPreviewRequest;
import tr.com.yavuzduran.importing.dto.ContactPreviewResponse;

@RestController
@RequestMapping("/imports/contacts")
class ContactImportController {

	private static final long MAX_FILE = 5L * 1024 * 1024;

	private final ContactImportService imports;

	ContactImportController(ContactImportService imports) {
		this.imports = imports;
	}

	/** Reads a {@code .vcf}, {@code .csv} or {@code .xlsx} file (multipart field {@code file}) and checks each row. */
	@PostMapping(path = "/preview-file", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	List<ContactPreviewResponse> previewFile(@AuthenticationPrincipal CurrentUser user,
			@RequestPart("file") MultipartFile file) throws IOException {
		try (var in = file.getInputStream()) {
			return imports.preview(user, ContactParser.parse(file.getOriginalFilename(), ContactParser.read(in, MAX_FILE)));
		}
	}

	/** Checks contacts picked from the phone's address book. */
	@PostMapping("/preview")
	List<ContactPreviewResponse> preview(@AuthenticationPrincipal CurrentUser user,
			@Valid @RequestBody ContactPreviewRequest request) {
		return imports.preview(user, request.contacts()
			.stream()
			.map(c -> new ContactRow(c.name(), c.phone(), c.email()))
			.toList());
	}

	@PostMapping
	ContactImportResponse importContacts(@AuthenticationPrincipal CurrentUser user,
			@Valid @RequestBody ContactImportRequest request) {
		return imports.importContacts(user, request);
	}

}
