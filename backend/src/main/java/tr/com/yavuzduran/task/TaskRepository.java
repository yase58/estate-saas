package tr.com.yavuzduran.task;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface TaskRepository extends JpaRepository<Task, UUID> {

	List<Task> findByAssigneeUserIdAndDoneAtIsNullAndDueAtBeforeOrderByDueAt(UUID assignee, Instant before);

	List<Task> findByCustomerIdAndDoneAtIsNullOrderByDueAt(UUID customerId);

	List<Task> findByCustomerIdAndAssigneeUserIdAndDoneAtIsNull(UUID customerId, UUID assigneeUserId);

	@Modifying(flushAutomatically = true)
	@Query("update Task t set t.customerId = :into where t.customerId = :from")
	int moveToCustomer(UUID from, UUID into);

}
