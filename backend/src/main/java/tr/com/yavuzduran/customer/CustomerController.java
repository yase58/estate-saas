package tr.com.yavuzduran.customer;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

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
import tr.com.yavuzduran.customer.dto.CustomerListResponse;
import tr.com.yavuzduran.customer.dto.CustomerRequest;
import tr.com.yavuzduran.customer.dto.CustomerResponse;
import tr.com.yavuzduran.customer.dto.DescriptionRequest;
import tr.com.yavuzduran.customer.dto.MergeRequest;
import tr.com.yavuzduran.customer.dto.PhoneCheckResponse;
import tr.com.yavuzduran.customer.dto.StatusRequest;
import tr.com.yavuzduran.project.ProjectCategory;

@RestController
@RequestMapping("/customers")
class CustomerController {

	private final CustomerService customers;

	CustomerController(CustomerService customers) {
		this.customers = customers;
	}

	/**
	 * @param q    name (fuzzy) or phone digits
	 * @param temperature any of these statuses
	 * @param projectCategory customers tagged with a project of this category
	 * @param owner only for office admins: customers of one agent
	 */
	@GetMapping
	CustomerListResponse list(@AuthenticationPrincipal CurrentUser user, @RequestParam(required = false) String q,
			@RequestParam(required = false) Set<Temperature> temperature,
			@RequestParam(required = false) @Min(0) @Max(100) Integer minScore,
			@RequestParam(required = false) @Min(0) @Max(100) Integer maxScore,
			@RequestParam(required = false) String tag,
			@RequestParam(required = false) ProjectCategory projectCategory,
			@RequestParam(required = false) UUID owner,
			@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "30") @Min(1) @Max(100) int size) {
		return customers.search(user, new CustomerFilter(q, temperature, minScore, maxScore, tag, null, owner),
				projectCategory, page, size);
	}

	@GetMapping("/tags")
	List<String> tags(@AuthenticationPrincipal CurrentUser user) {
		return customers.tags(user);
	}

	@GetMapping("/phone-check")
	PhoneCheckResponse phoneCheck(@AuthenticationPrincipal CurrentUser user, @RequestParam String phone,
			@RequestParam(required = false) UUID exclude) {
		return customers.checkPhone(user, phone, exclude);
	}

	/** Customers sharing a phone number, grouped (only those the caller sees). */
	@GetMapping("/duplicates")
	List<List<CustomerResponse>> duplicates(@AuthenticationPrincipal CurrentUser user) {
		return customers.duplicates(user);
	}

	/** Merges {@code duplicateId} into this customer and deletes the duplicate. */
	@PostMapping("/{id}/merge")
	CustomerResponse merge(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
			@Valid @RequestBody MergeRequest request) {
		String block = "[" + java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")
			.format(java.time.ZonedDateTime.now(java.time.ZoneId.of("Europe/Istanbul"))) + ", Birleştirilen kayıt]";
		return customers.merge(user, id, request.duplicateId(), block);
	}

	@GetMapping("/{id}")
	CustomerResponse get(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
		return customers.getResponse(user, id);
	}

	/** @param allowDuplicatePhone save even if another customer of the office has this phone (409 otherwise) */
	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	CustomerResponse create(@AuthenticationPrincipal CurrentUser user, @Valid @RequestBody CustomerRequest request,
			@RequestParam(defaultValue = "false") boolean allowDuplicatePhone) {
		return customers.create(user, request, allowDuplicatePhone);
	}

	@PutMapping("/{id}")
	CustomerResponse update(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
			@Valid @RequestBody CustomerRequest request,
			@RequestParam(defaultValue = "false") boolean allowDuplicatePhone) {
		return customers.update(user, id, request, allowDuplicatePhone);
	}

	@PutMapping("/{id}/description")
	CustomerResponse updateDescription(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
			@Valid @RequestBody DescriptionRequest request) {
		return customers.updateDescription(user, id, request.description());
	}

	/** Temperature and score only (quick update from the note screen). */
	@PutMapping("/{id}/status")
	CustomerResponse updateStatus(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
			@Valid @RequestBody StatusRequest request) {
		return customers.updateStatus(user, id, request.temperature(), request.score());
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
		customers.delete(user, id);
	}

}
