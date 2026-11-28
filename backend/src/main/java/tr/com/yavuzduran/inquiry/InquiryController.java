package tr.com.yavuzduran.inquiry;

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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.inquiry.dto.InquiryDescriptionRequest;
import tr.com.yavuzduran.inquiry.dto.InquiryRequest;
import tr.com.yavuzduran.inquiry.dto.InquiryResponse;

@RestController
@RequestMapping("/inquiries")
class InquiryController {

	private final InquiryService inquiries;

	InquiryController(InquiryService inquiries) {
		this.inquiries = inquiries;
	}

	@GetMapping
	List<InquiryResponse> list(@AuthenticationPrincipal CurrentUser user,
			@RequestParam(required = false) UUID customerId, @RequestParam(required = false) InquiryStatus status) {
		return inquiries.list(user, customerId, status);
	}

	@GetMapping("/{id}")
	InquiryResponse get(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
		return inquiries.getResponse(user, id);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	InquiryResponse create(@AuthenticationPrincipal CurrentUser user, @Valid @RequestBody InquiryRequest request) {
		return inquiries.create(user, request);
	}

	@PutMapping("/{id}")
	InquiryResponse update(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
			@Valid @RequestBody InquiryRequest request) {
		return inquiries.update(user, id, request);
	}

	@PutMapping("/{id}/description")
	InquiryResponse updateDescription(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
			@Valid @RequestBody InquiryDescriptionRequest request) {
		return inquiries.updateDescription(user, id, request.description());
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
		inquiries.delete(user, id);
	}

}
