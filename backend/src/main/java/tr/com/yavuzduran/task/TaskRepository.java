package tr.com.yavuzduran.task;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface TaskRepository extends JpaRepository<Task, UUID> {

	List<Task> findByAssigneeUserIdAndDoneAtIsNullAndDueAtBeforeOrderByDueAt(UUID assignee, Instant before);

	List<Task> findTop1000ByAssigneeUserIdAndDoneAtIsNullAndDueAtAfterOrderByDueAt(UUID assignee, Instant after);

	List<Task> findByCustomerIdAndDoneAtIsNullOrderByDueAt(UUID customerId);

	List<Task> findByCustomerIdAndAssigneeUserIdAndDoneAtIsNull(UUID customerId, UUID assigneeUserId);

	List<Task> findByCustomerId(UUID customerId);

	boolean existsByCustomerIdAndDoneAtIsNull(UUID customerId);

}
