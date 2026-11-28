package tr.com.yavuzduran.customer;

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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.customer.dto.CustomerRequest;
import tr.com.yavuzduran.customer.dto.CustomerResponse;

@RestController
@RequestMapping("/customers")
class CustomerController {

	private final CustomerService customers;

	CustomerController(CustomerService customers) {
		this.customers = customers;
	}

	@GetMapping
	List<CustomerResponse> list(@AuthenticationPrincipal CurrentUser user) {
		return customers.list(user).stream().map(CustomerResponse::of).toList();
	}

	@GetMapping("/{id}")
	CustomerResponse get(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
		return CustomerResponse.of(customers.get(user, id));
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	CustomerResponse create(@AuthenticationPrincipal CurrentUser user, @Valid @RequestBody CustomerRequest request) {
		return CustomerResponse.of(customers.create(user, request));
	}

	@PutMapping("/{id}")
	CustomerResponse update(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
			@Valid @RequestBody CustomerRequest request) {
		return CustomerResponse.of(customers.update(user, id, request));
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
		customers.delete(user, id);
	}

}
