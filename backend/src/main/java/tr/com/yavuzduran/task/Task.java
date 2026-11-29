package tr.com.yavuzduran.task;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import tr.com.yavuzduran.tenant.TenantEntity;

/** A follow-up ("call back", "show the flat") assigned to one user, usually about one customer. */
@Entity
@Table(name = "tasks")
public class Task extends TenantEntity {

	@Column(name = "customer_id")
	private UUID customerId;

	@Column(name = "assignee_user_id", nullable = false)
	private UUID assigneeUserId;

	@Column(nullable = false)
	private String title;

	private String notes;

	@Column(name = "due_at", nullable = false)
	private Instant dueAt;

	@Column(name = "done_at")
	private Instant doneAt;

	/** Created by the cooling-customer alert (#18), not by a person. */
	@Column(nullable = false, updatable = false)
	private boolean auto;

	protected Task() {
	}

	public Task(UUID customerId, UUID assigneeUserId, String title, String notes, Instant dueAt) {
		this.customerId = customerId;
		this.assigneeUserId = assigneeUserId;
		this.title = title;
		this.notes = notes;
		this.dueAt = dueAt;
	}

	static Task automatic(UUID customerId, UUID assigneeUserId, String title, Instant dueAt) {
		var task = new Task(customerId, assigneeUserId, title, null, dueAt);
		task.auto = true;
		return task;
	}

	public boolean isAuto() {
		return auto;
	}

	public UUID getCustomerId() {
		return customerId;
	}

	public UUID getAssigneeUserId() {
		return assigneeUserId;
	}

	public String getTitle() {
		return title;
	}

	public String getNotes() {
		return notes;
	}

	public Instant getDueAt() {
		return dueAt;
	}

	public Instant getDoneAt() {
		return doneAt;
	}

	public boolean isDone() {
		return doneAt != null;
	}

	public void update(String title, String notes, Instant dueAt) {
		this.title = title;
		this.notes = notes;
		this.dueAt = dueAt;
	}

	/** A merged duplicate's task now belongs to the kept customer. */
	public void moveToCustomer(UUID customerId) {
		this.customerId = customerId;
	}

	public void reassign(UUID assigneeUserId) {
		this.assigneeUserId = assigneeUserId;
	}

	public void complete(Instant at) {
		this.doneAt = at;
	}

	public void reopen() {
		this.doneAt = null;
	}

}
