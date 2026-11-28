package tr.com.yavuzduran.task;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface TaskRepository extends JpaRepository<Task, UUID> {

	List<Task> findByAssigneeUserIdAndDoneAtIsNullAndDueAtBeforeOrderByDueAt(UUID assignee, Instant before);

	List<Task> findByCustomerIdAndDoneAtIsNullOrderByDueAt(UUID customerId);

	List<Task> findByCustomerIdAndAssigneeUserIdAndDoneAtIsNull(UUID customerId, UUID assigneeUserId);

}
