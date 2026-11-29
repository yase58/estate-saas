package tr.com.yavuzduran.task;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.common.NotFoundException;
import tr.com.yavuzduran.customer.Customer;
import tr.com.yavuzduran.customer.CustomerReassigned;
import tr.com.yavuzduran.customer.CustomerService;
import tr.com.yavuzduran.task.dto.AgendaResponse;
import tr.com.yavuzduran.task.dto.TaskResponse;

/**
 * Follow-up tasks (#5). A task belongs to its assignee; the office admin can see and edit all of them. Tasks about
 * a customer can only be created by someone who may see that customer.
 */
@Service
public class TaskService {

	private final TaskRepository tasks;

	private final CustomerService customers;

	private final Clock clock;

	TaskService(TaskRepository tasks, CustomerService customers, Clock businessClock) {
		this.tasks = tasks;
		this.customers = customers;
		this.clock = businessClock;
	}

	@Transactional
	public TaskResponse create(CurrentUser user, UUID customerId, String title, String notes, Instant dueAt) {
		if (customerId != null) {
			customers.get(user, customerId);
		}
		var task = tasks.save(new Task(customerId, user.userId(), title.strip(), blankToNull(notes), dueAt));
		return responses(user, List.of(task)).getFirst();
	}

	@Transactional
	public TaskResponse update(CurrentUser user, UUID id, String title, String notes, Instant dueAt) {
		var task = visible(user, id);
		task.update(title.strip(), blankToNull(notes), dueAt);
		return responses(user, List.of(task)).getFirst();
	}

	@Transactional
	public TaskResponse complete(CurrentUser user, UUID id) {
		var task = visible(user, id);
		task.complete(clock.instant());
		return responses(user, List.of(task)).getFirst();
	}

	@Transactional
	public TaskResponse reopen(CurrentUser user, UUID id) {
		var task = visible(user, id);
		task.reopen();
		return responses(user, List.of(task)).getFirst();
	}

	@Transactional
	public void delete(CurrentUser user, UUID id) {
		tasks.delete(visible(user, id));
	}

	/**
	 * A user's open tasks due after {@code from}, for their calendar feed (#26). The feed is the user's own, so
	 * this is the user's tasks whatever their role.
	 */
	@Transactional(readOnly = true)
	public List<CalendarTask> calendar(UUID assignee, Instant from) {
		var open = tasks.findTop1000ByAssigneeUserIdAndDoneAtIsNullAndDueAtAfterOrderByDueAt(assignee, from);
		var names = customers.namesOf(open.stream().map(Task::getCustomerId).filter(java.util.Objects::nonNull).toList());
		return open.stream()
			.map(t -> new CalendarTask(t.getId(), t.getTitle(), t.getNotes(), t.getDueAt(), t.getUpdatedAt(),
					t.getCustomerId(), t.getCustomerId() == null ? null : names.get(t.getCustomerId())))
			.toList();
	}

	/** The caller's open tasks: overdue, today, tomorrow and the following week, by Istanbul calendar day. */
	@Transactional(readOnly = true)
	public AgendaResponse agenda(CurrentUser user) {
		ZoneId zone = clock.getZone();
		LocalDate today = LocalDate.now(clock);
		Instant startToday = today.atStartOfDay(zone).toInstant();
		Instant startTomorrow = today.plusDays(1).atStartOfDay(zone).toInstant();
		Instant startDayAfter = today.plusDays(2).atStartOfDay(zone).toInstant();
		Instant end = today.plusDays(9).atStartOfDay(zone).toInstant();
		var open = responses(user,
				tasks.findByAssigneeUserIdAndDoneAtIsNullAndDueAtBeforeOrderByDueAt(user.userId(), end));
		return new AgendaResponse(today, between(open, Instant.MIN, startToday),
				between(open, startToday, startTomorrow), between(open, startTomorrow, startDayAfter),
				between(open, startDayAfter, end));
	}

	/** Open tasks about one customer the caller may see. */
	@Transactional(readOnly = true)
	public List<TaskResponse> openForCustomer(CurrentUser user, UUID customerId) {
		customers.get(user, customerId);
		var open = tasks.findByCustomerIdAndDoneAtIsNullOrderByDueAt(customerId)
			.stream()
			.filter(t -> user.isOfficeAdmin() || t.getAssigneeUserId().equals(user.userId()))
			.toList();
		return responses(user, open);
	}

	/**
	 * Tasks of a merged duplicate move to the kept customer (#12). Open ones of the duplicate's agent go to the kept
	 * customer's agent, like a reassignment: the previous agent would keep tasks about a customer they cannot see.
	 */
	@EventListener
	void onCustomerMerging(tr.com.yavuzduran.customer.CustomerMerging event) {
		boolean otherAgent = !event.fromOwnerUserId().equals(event.intoOwnerUserId());
		tasks.findByCustomerId(event.fromCustomerId()).forEach(t -> {
			t.moveToCustomer(event.intoCustomerId());
			if (otherAgent && t.getDoneAt() == null && t.getAssigneeUserId().equals(event.fromOwnerUserId())) {
				t.reassign(event.intoOwnerUserId());
			}
		});
	}

	/** Open follow-ups move with the customer, so the previous agent keeps no tasks (or notes) about them. */

	@EventListener
	void onCustomerReassigned(CustomerReassigned event) {
		tasks.findByCustomerIdAndAssigneeUserIdAndDoneAtIsNull(event.customerId(), event.fromUserId())
			.forEach(t -> t.reassign(event.toUserId()));
	}

	private Task visible(CurrentUser user, UUID id) {
		return tasks.findById(id)
			.filter(t -> user.isOfficeAdmin() || t.getAssigneeUserId().equals(user.userId()))
			.orElseThrow(() -> new NotFoundException("Görev bulunamadı"));
	}

	/**
	 * Adds the customer summary. Customer details are only included when the caller may see the customer (a task
	 * can outlive a reassignment).
	 */
	private List<TaskResponse> responses(CurrentUser user, List<Task> list) {
		var ids = list.stream().map(Task::getCustomerId).filter(java.util.Objects::nonNull).distinct().toList();
		Map<UUID, Customer> visible = customers.visibleByIds(user, ids)
			.stream()
			.collect(Collectors.toMap(Customer::getId, Function.identity()));
		return list.stream().map(t -> {
			Customer c = t.getCustomerId() == null ? null : visible.get(t.getCustomerId());
			return new TaskResponse(t.getId(), t.getTitle(), t.getNotes(), t.getDueAt(), t.getDoneAt(),
					t.getAssigneeUserId(), c == null ? null : c.getId(), c == null ? null : c.getFullName(),
					c == null ? null : c.getPhone(), c == null ? null : c.getTemperature(),
					c == null ? List.of() : c.getTags());
		}).toList();
	}

	private static List<TaskResponse> between(List<TaskResponse> tasks, Instant from, Instant to) {
		return tasks.stream().filter(t -> !t.dueAt().isBefore(from) && t.dueAt().isBefore(to)).toList();
	}

	private static String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value.strip();
	}

	/**
	 * Cooling-customer alert (#18): a follow-up due today for every hot or positive customer of the office not
	 * contacted for the office's number of days, unless the customer already has an open task. Job body, runs in
	 * the office's tenant; returns how many were created.
	 */
	@Transactional
	public int createCoolingFollowUps(int days) {
		Instant now = clock.instant();
		Instant due = LocalDate.now(clock).atTime(10, 0).atZone(clock.getZone()).toInstant();
		int created = 0;
		for (Customer c : customers.cooling(null, now.minus(java.time.Duration.ofDays(days)))) {
			if (tasks.existsByCustomerIdAndDoneAtIsNull(c.getId())) {
				continue;
			}
			tasks.save(Task.automatic(c.getId(), c.getOwnerUserId(),
					"Soğumadan arayın: " + days + " gündür görüşülmedi", due.isBefore(now) ? now : due));
			created++;
		}
		return created;
	}

}
