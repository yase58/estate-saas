package tr.com.yavuzduran.pool;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.listing.DealType;
import tr.com.yavuzduran.listing.PropertyType;
import tr.com.yavuzduran.pool.dto.ContactRequestAnswer;
import tr.com.yavuzduran.pool.dto.ContactRequestCreate;
import tr.com.yavuzduran.pool.dto.ContactRequestResponse;
import tr.com.yavuzduran.pool.dto.PoolInquiryResponse;
import tr.com.yavuzduran.pool.dto.PoolListingResponse;

/** Other offices' pooled listings and inquiries, and contact requests between offices (#16). */
@RestController
@RequestMapping("/pool")
class PoolController {

	private final PoolService pool;

	PoolController(PoolService pool) {
		this.pool = pool;
	}

	@GetMapping("/listings")
	List<PoolListingResponse> listings(@AuthenticationPrincipal CurrentUser user,
			@RequestParam(required = false) DealType dealType, @RequestParam(required = false) PropertyType propertyType,
			@RequestParam(required = false) Integer provinceId) {
		return pool.listings(user, dealType, propertyType, provinceId);
	}

	@GetMapping("/listings/{id}")
	PoolListingResponse listing(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
		return pool.listing(user, id);
	}

	@GetMapping("/inquiries")
	List<PoolInquiryResponse> inquiries(@AuthenticationPrincipal CurrentUser user,
			@RequestParam(required = false) DealType dealType, @RequestParam(required = false) PropertyType propertyType,
			@RequestParam(required = false) Integer provinceId) {
		return pool.inquiries(user, dealType, propertyType, provinceId);
	}

	@GetMapping("/contact-requests")
	List<ContactRequestResponse> contactRequests(@AuthenticationPrincipal CurrentUser user) {
		return pool.contactRequests(user);
	}

	@PostMapping("/contact-requests")
	@ResponseStatus(HttpStatus.CREATED)
	ContactRequestResponse requestContact(@AuthenticationPrincipal CurrentUser user,
			@Valid @RequestBody ContactRequestCreate request) {
		return pool.requestContact(user, request);
	}

	@PostMapping("/contact-requests/{id}/answer")
	ContactRequestResponse answer(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
			@Valid @RequestBody ContactRequestAnswer answer) {
		return pool.answer(user, id, answer.accept(), answer.note());
	}

}
