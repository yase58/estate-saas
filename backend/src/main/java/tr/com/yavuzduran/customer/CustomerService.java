package tr.com.yavuzduran.customer;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.common.NotFoundException;
import tr.com.yavuzduran.common.PhoneNumbers;
import tr.com.yavuzduran.customer.dto.CustomerRequest;
import tr.com.yavuzduran.user.User;
import tr.com.yavuzduran.user.UserService;

/**
 * Customers of the current office. Tenant isolation comes from Hibernate + RLS; on top of that an {@code AGENT}
 * only reaches customers assigned to them (ADR-0006). A customer the caller may not see is reported as not found.
 */
@Service
public class CustomerService {

	private final CustomerRepository customers;

	private final UserService users;

	private final PhoneNumbers phones;

	CustomerService(CustomerRepository customers, UserService users, PhoneNumbers phones) {
		this.customers = customers;
		this.users = users;
		this.phones = phones;
	}

	@Transactional(readOnly = true)
	public List<Customer> list(CurrentUser user) {
		return user.isOfficeAdmin() ? customers.findAllByOrderByUpdatedAtDesc()
				: customers.findAllByOwnerUserIdOrderByUpdatedAtDesc(user.userId());
	}

	@Transactional(readOnly = true)
	public Customer get(CurrentUser user, UUID id) {
		return visible(user, id);
	}

	@Transactional
	public Customer create(CurrentUser user, CustomerRequest request) {
		var customer = new Customer(resolveOwner(user, request.ownerUserId(), user.userId()), request.fullName());
		apply(customer, request);
		return customers.save(customer);
	}

	@Transactional
	public Customer update(CurrentUser user, UUID id, CustomerRequest request) {
		var customer = visible(user, id);
		customer.assignTo(resolveOwner(user, request.ownerUserId(), customer.getOwnerUserId()));
		apply(customer, request);
		return customer;
	}

	@Transactional
	public void delete(CurrentUser user, UUID id) {
		customers.delete(visible(user, id));
	}

	private Customer visible(CurrentUser user, UUID id) {
		return customers.findById(id)
			.filter(c -> user.isOfficeAdmin() || c.getOwnerUserId().equals(user.userId()))
			.orElseThrow(() -> new NotFoundException("Müşteri bulunamadı"));
	}

	/** Agents cannot hand customers to someone else; the admin may assign to any active user of the office. */
	private UUID resolveOwner(CurrentUser user, UUID requested, UUID fallback) {
		if (requested == null || requested.equals(fallback)) {
			return fallback;
		}
		if (!user.isOfficeAdmin()) {
			throw new IllegalArgumentException("Müşteriyi başka bir danışmana yalnızca ofis yöneticisi atayabilir");
		}
		return users.find(requested)
			.filter(User::isActive)
			.map(User::getId)
			.orElseThrow(() -> new IllegalArgumentException("Atanacak danışman bulunamadı"));
	}

	private void apply(Customer customer, CustomerRequest r) {
		customer.updateDetails(r.fullName().trim(), phones.normalize(r.phone()), blankToNull(r.email()),
				r.temperature(), r.score(), r.budgetMin(), r.budgetMax(), blankToNull(r.budgetNote()),
				r.description());
	}

	private static String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}

}
