package tr.com.yavuzduran.customer;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tr.com.yavuzduran.common.BadRequestException;
import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.common.ConflictException;
import tr.com.yavuzduran.common.NotFoundException;
import tr.com.yavuzduran.common.PhoneNumbers;
import tr.com.yavuzduran.customer.dto.CustomerListResponse;
import tr.com.yavuzduran.customer.dto.CustomerRequest;
import tr.com.yavuzduran.customer.dto.CustomerResponse;
import tr.com.yavuzduran.customer.dto.PhoneCheckResponse;
import tr.com.yavuzduran.project.ProjectCategory;
import tr.com.yavuzduran.project.ProjectRenamed;
import tr.com.yavuzduran.project.ProjectService;
import tr.com.yavuzduran.tenant.TenantContext;
import tr.com.yavuzduran.user.User;
import tr.com.yavuzduran.user.UserService;

/**
 * Customers of the current office. Tenant isolation comes from Hibernate + RLS; on top of that an {@code AGENT}
 * only reaches customers assigned to them (ADR-0006). A customer the caller may not see is reported as not found.
 */
@Service
public class CustomerService {

	private static final Locale TR = Locale.forLanguageTag("tr");

	private final CustomerRepository customers;

	private final CustomerSearch search;

	private final UserService users;

	private final PhoneNumbers phones;

	private final ApplicationEventPublisher events;

	private final ProjectService projects;

	private final tr.com.yavuzduran.audit.AuditService audit;

	CustomerService(CustomerRepository customers, CustomerSearch search, UserService users, PhoneNumbers phones,
			ApplicationEventPublisher events, ProjectService projects,
			@org.springframework.context.annotation.Lazy tr.com.yavuzduran.audit.AuditService audit) {
		this.audit = audit;
		this.projects = projects;
		this.customers = customers;
		this.search = search;
		this.users = users;
		this.phones = phones;
		this.events = events;
	}

	@Transactional(readOnly = true)
	public CustomerListResponse search(CurrentUser user, CustomerFilter filter, ProjectCategory projectCategory,
			int page, int size) {
		var scoped = new CustomerFilter(filter.query(), filter.temperatures(), filter.minScore(), filter.maxScore(),
				filter.tag(), projectCategory == null ? null : projects.names(projectCategory),
				user.isOfficeAdmin() ? filter.ownerUserId() : user.userId());
		var result = search.search(scoped, page, size);
		var names = ownerNames();
		return new CustomerListResponse(result.items().stream().map(c -> toResponse(c, names)).toList(), result.total(), page,
				size);
	}

	@Transactional(readOnly = true)
	public CustomerResponse getResponse(CurrentUser user, UUID id) {
		return toResponse(visible(user, id), ownerNames());
	}

	/** Customers among {@code ids} the caller may see (for summaries in other features). */
	@Transactional(readOnly = true)
	public List<Customer> visibleByIds(CurrentUser user, java.util.Collection<UUID> ids) {
		if (ids.isEmpty()) {
			return List.of();
		}
		return customers.findAllById(ids)
			.stream()
			.filter(c -> user.isOfficeAdmin() || c.getOwnerUserId().equals(user.userId()))
			.toList();
	}

	/** Names of customers by id, without a visibility check (callers already checked the rows that refer to them). */
	@Transactional(readOnly = true)
	public Map<UUID, String> namesOf(java.util.Collection<UUID> ids) {
		return customers.findAllById(ids).stream().collect(Collectors.toMap(Customer::getId, Customer::getFullName));
	}

	/** Quick status update from the note screen (#5). */
	@Transactional
	public CustomerResponse updateStatus(CurrentUser user, UUID id, Temperature temperature, int score) {
		var c = visible(user, id);
		c.updateDetails(c.getFullName(), c.getPhone(), c.getEmail(), temperature, score, c.getBudgetMin(),
				c.getBudgetMax(), c.getBudgetNote(), c.getDescription());
		return toResponse(c, ownerNames());
	}

	/** For other features (interactions, tasks): the customer if the caller may see it, otherwise 404. */
	@Transactional(readOnly = true)
	public Customer get(CurrentUser user, UUID id) {
		return visible(user, id);
	}

	@Transactional
	public CustomerResponse create(CurrentUser user, CustomerRequest request, boolean allowDuplicatePhone) {
		var customer = new Customer(resolveOwner(user, request.ownerUserId(), user.userId()), request.fullName());
		apply(customer, request, allowDuplicatePhone);
		return toResponse(customers.save(customer), ownerNames());
	}

	@Transactional
	public CustomerResponse update(CurrentUser user, UUID id, CustomerRequest request, boolean allowDuplicatePhone) {
		var customer = visible(user, id);
		UUID previousOwner = customer.getOwnerUserId();
		customer.assignTo(resolveOwner(user, request.ownerUserId(), previousOwner));
		if (!previousOwner.equals(customer.getOwnerUserId())) {
			events.publishEvent(new CustomerReassigned(id, previousOwner, customer.getOwnerUserId()));
		}
		apply(customer, request, allowDuplicatePhone);
		return toResponse(customer, ownerNames());
	}

	@Transactional
	public CustomerResponse updateDescription(CurrentUser user, UUID id, String description) {
		var customer = visible(user, id);
		customer.replaceDescription(description);
		return toResponse(customer, ownerNames());
	}

	/** Marks a contact (note, call, voice memo) with the customer. */
	@Transactional
	public void touchContact(CurrentUser user, UUID id, Instant at) {
		visible(user, id).touchContact(at);
	}

	/**
	 * Appends a labelled block to the description; existing text is never changed (CLAUDE.md rule 5).
	 * <p>
	 * <b>No visibility check:</b> only for callers that already checked access with {@link #get} in the same
	 * request, or for background jobs running as the system inside the customer's tenant.
	 */
	@Transactional
	public void appendSystemBlock(UUID customerId, String block) {
		// locked: two notes finishing at once (or a merge) must not lose each other's block
		var c = customers.findLockedById(customerId).orElseThrow(() -> new NotFoundException("Müşteri bulunamadı"));
		String current = c.getDescription();
		c.replaceDescription(current.isBlank() ? block : current.stripTrailing() + "\n\n" + block);
	}

	/** A renamed project keeps its interested customers: their tag follows the new name (all agents' customers). */
	@EventListener
	void onProjectRenamed(ProjectRenamed event) {
		for (Customer c : customers.findByTag(event.oldName())) {
			String old = event.oldName().toLowerCase(TR);
			c.replaceTags(normalizeTags(
					c.getTags().stream().map(t -> t.toLowerCase(TR).equals(old) ? event.newName() : t).toList()));
		}
	}

	/**
	 * Adds an imported contact's tags (and e-mail, if none) to an existing customer the caller sees (#12). Nothing the
	 * agent wrote is changed.
	 */
	@Transactional
	public CustomerResponse mergeImport(CurrentUser user, UUID id, List<String> tags, String email) {
		var c = visible(user, id);
		var all = new ArrayList<>(c.getTags());
		if (tags != null) {
			all.addAll(tags);
		}
		c.replaceTags(normalizeTags(all).stream().limit(20).toList());
		c.fillEmail(email);
		return toResponse(c, ownerNames());
	}

	/** Groups of customers the caller sees that share a phone number (#12). */
	@Transactional(readOnly = true)
	public List<List<CustomerResponse>> duplicates(CurrentUser user) {
		var names = ownerNames();
		return customers.findSharingPhone()
			.stream()
			.filter(c -> user.isOfficeAdmin() || c.getOwnerUserId().equals(user.userId()))
			.collect(Collectors.groupingBy(Customer::getPhone, LinkedHashMap::new, Collectors.toList()))
			.values()
			.stream()
			.filter(group -> group.size() > 1)
			.map(group -> group.stream().map(c -> toResponse(c, names)).toList())
			.toList();
	}

	/**
	 * Merges a duplicate into the customer to keep (#12): history, tasks and inquiries move over, tags are joined,
	 * empty phone/e-mail are filled, and the duplicate's description is appended as a labelled block (never
	 * overwritten). The duplicate is deleted. The office admin may merge any two; an agent only their own.
	 */
	@Transactional
	public CustomerResponse merge(CurrentUser user, UUID keepId, UUID duplicateId, String mergedBlock) {
		if (keepId.equals(duplicateId)) {
			throw new BadRequestException("Bir müşteri kendisiyle birleştirilemez");
		}
		// both rows locked in id order, so two merges of the same pair cannot deadlock and nothing writes meanwhile
		for (UUID id : keepId.compareTo(duplicateId) < 0 ? List.of(keepId, duplicateId) : List.of(duplicateId, keepId)) {
			customers.findLockedById(id);
		}
		var keep = visible(user, keepId);
		var duplicate = visible(user, duplicateId);
		events.publishEvent(new CustomerMerging(duplicateId, duplicate.getOwnerUserId(), keepId, keep.getOwnerUserId()));
		var tags = new ArrayList<>(keep.getTags());
		tags.addAll(duplicate.getTags());
		keep.replaceTags(normalizeTags(tags).stream().limit(20).toList());
		keep.fillEmail(duplicate.getEmail());
		// empty fields of the kept customer are filled; anything already written there stays
		boolean noBudget = keep.getBudgetMin() == null && keep.getBudgetMax() == null;
		String budgetNote = keep.getBudgetNote();
		if (duplicate.getBudgetNote() != null && !duplicate.getBudgetNote().isBlank()) {
			budgetNote = budgetNote == null || budgetNote.isBlank() ? duplicate.getBudgetNote()
					: budgetNote.contains(duplicate.getBudgetNote()) ? budgetNote
							: budgetNote.strip() + " / " + duplicate.getBudgetNote().strip();
		}
		keep.updateDetails(keep.getFullName(), keep.getPhone() == null ? duplicate.getPhone() : keep.getPhone(),
				keep.getEmail(), keep.getTemperature(), Math.max(keep.getScore(), duplicate.getScore()),
				noBudget ? duplicate.getBudgetMin() : keep.getBudgetMin(),
				noBudget ? duplicate.getBudgetMax() : keep.getBudgetMax(), budgetNote, keep.getDescription());
		if (keep.getSource() == null) {
			keep.changeSource(duplicate.getSource());
		}
		if (duplicate.getLastContactAt() != null) {
			keep.touchContact(duplicate.getLastContactAt());
		}
		String other = duplicate.getFullName().equalsIgnoreCase(keep.getFullName()) ? ""
				: "Diğer kayıttaki ad: " + duplicate.getFullName() + "\n";
		if (!duplicate.getDescription().isBlank() || !other.isEmpty()) {
			String block = (mergedBlock + " " + other + duplicate.getDescription().strip()).strip();
			String current = keep.getDescription();
			keep.replaceDescription(current.isBlank() ? block : current.stripTrailing() + "\n\n" + block);
		}
		events.publishEvent(new CustomerDeleting(duplicateId));
		audit.record(user, tr.com.yavuzduran.audit.AuditAction.CUSTOMERS_MERGED, "CUSTOMER", keepId,
				duplicate.getFullName() + " → " + keep.getFullName());
		customers.delete(duplicate);
		customers.flush();
		return toResponse(keep, ownerNames());
	}

	@Transactional
	public void delete(CurrentUser user, UUID id) {
		var customer = visible(user, id);
		events.publishEvent(new CustomerDeleting(id));
		audit.record(user, tr.com.yavuzduran.audit.AuditAction.CUSTOMER_DELETED, "CUSTOMER", id,
				customer.getFullName());
		customers.delete(customer);
	}

	@Transactional(readOnly = true)
	public List<String> tags(CurrentUser user) {
		UUID tenant = TenantContext.require();
		return user.isOfficeAdmin() ? customers.findAllTags(tenant) : customers.findTagsOfOwner(tenant, user.userId());
	}

	/** Office-wide duplicate check; other agents' customers are only revealed by the responsible agent's name. */
	@Transactional(readOnly = true)
	public PhoneCheckResponse checkPhone(CurrentUser user, String rawPhone, UUID excludeCustomerId) {
		String phone;
		try {
			phone = phones.normalize(rawPhone);
		}
		catch (BadRequestException ex) {
			return new PhoneCheckResponse(null, false, null, null, null);
		}
		if (phone == null) {
			return new PhoneCheckResponse(null, false, null, null, null);
		}
		// a customer the caller sees wins, so an agent is offered a merge into their own record
		var existing = customers.findByPhone(phone)
			.stream()
			.filter(c -> !c.getId().equals(excludeCustomerId))
			.min(java.util.Comparator.comparing(
					(Customer c) -> !(user.isOfficeAdmin() || c.getOwnerUserId().equals(user.userId()))));
		if (existing.isEmpty()) {
			return new PhoneCheckResponse(phone, false, null, null, null);
		}
		Customer c = existing.get();
		String owner = ownerNames().get(c.getOwnerUserId());
		boolean canSee = user.isOfficeAdmin() || c.getOwnerUserId().equals(user.userId());
		return canSee ? new PhoneCheckResponse(phone, true, c.getId(), c.getFullName(), owner)
				: new PhoneCheckResponse(phone, true, null, null, owner);
	}

	/** Locks a customer the caller may see (row lock until commit), for writers that must not interleave. */
	@Transactional
	public void lockVisible(CurrentUser user, UUID id) {
		customers.findLockedById(id)
			.filter(c -> user.isOfficeAdmin() || c.getOwnerUserId().equals(user.userId()))
			.orElseThrow(() -> new NotFoundException("Müşteri bulunamadı"));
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
			throw new BadRequestException("Müşteriyi başka bir danışmana yalnızca ofis yöneticisi atayabilir");
		}
		return users.find(requested)
			.filter(User::isActive)
			.map(User::getId)
			.orElseThrow(() -> new BadRequestException("Atanacak danışman bulunamadı"));
	}

	private void apply(Customer customer, CustomerRequest r, boolean allowDuplicatePhone) {
		String phone = phones.normalize(r.phone());
		if (phone != null && !phone.equals(customer.getPhone()) && !allowDuplicatePhone) {
			boolean taken = customers.findByPhone(phone).stream().anyMatch(c -> !c.getId().equals(customer.getId()));
			if (taken) {
				throw new ConflictException("Bu telefon numarası ofiste başka bir müşteride kayıtlı");
			}
		}
		customer.updateDetails(r.fullName().trim(), phone, blankToNull(r.email()), r.temperature(), r.score(),
				r.budgetMin(), r.budgetMax(), blankToNull(r.budgetNote()), r.description());
		customer.replaceTags(normalizeTags(r.tags()));
		customer.changeSource(r.source());
	}

	/** Trims, collapses spaces and drops case-insensitive duplicates (Turkish casing), keeping the first spelling. */
	static List<String> normalizeTags(List<String> tags) {
		if (tags == null) {
			return List.of();
		}
		Map<String, String> unique = new LinkedHashMap<>();
		for (String tag : tags) {
			if (tag == null) {
				continue;
			}
			String clean = tag.trim().replaceAll("\\s+", " ");
			if (!clean.isEmpty()) {
				unique.putIfAbsent(clean.toLowerCase(TR), clean);
			}
		}
		return new ArrayList<>(unique.values());
	}

	private Map<UUID, String> ownerNames() {
		return users.list().stream().collect(Collectors.toMap(User::getId, User::getFullName, (a, b) -> a));
	}

	private static CustomerResponse toResponse(Customer c, Map<UUID, String> names) {
		return CustomerResponse.of(c, names.get(c.getOwnerUserId()));
	}

	private static String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}

	/**
	 * Hot and positive customers not contacted since {@code cutoff} (#18). Office-wide for jobs ({@code user} null),
	 * otherwise the ones the user sees.
	 */
	@Transactional(readOnly = true)
	public List<Customer> cooling(CurrentUser user, Instant cutoff) {
		return customers.findCooling(cutoff)
			.stream()
			.filter(c -> user == null || user.isOfficeAdmin() || c.getOwnerUserId().equals(user.userId()))
			.toList();
	}

}
