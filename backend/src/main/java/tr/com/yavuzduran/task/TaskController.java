package tr.com.yavuzduran.task;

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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.task.dto.AgendaResponse;
import tr.com.yavuzduran.task.dto.TaskRequest;
import tr.com.yavuzduran.task.dto.TaskResponse;
import tr.com.yavuzduran.task.dto.TaskUpdateRequest;

@RestController
class TaskController {

	private final TaskService tasks;

	TaskController(TaskService tasks) {
		this.tasks = tasks;
	}

	@GetMapping("/tasks/agenda")
	AgendaResponse agenda(@AuthenticationPrincipal CurrentUser user) {
		return tasks.agenda(user);
	}

	@GetMapping("/customers/{customerId}/tasks")
	List<TaskResponse> forCustomer(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID customerId) {
		return tasks.openForCustomer(user, customerId);
	}

	@PostMapping("/tasks")
	@ResponseStatus(HttpStatus.CREATED)
	TaskResponse create(@AuthenticationPrincipal CurrentUser user, @Valid @RequestBody TaskRequest request) {
		return tasks.create(user, request.customerId(), request.title(), request.notes(), request.dueAt());
	}

	/** Edit or postpone. */
	@PutMapping("/tasks/{id}")
	TaskResponse update(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
			@Valid @RequestBody TaskUpdateRequest request) {
		return tasks.update(user, id, request.title(), request.notes(), request.dueAt());
	}

	@PostMapping("/tasks/{id}/done")
	TaskResponse complete(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
		return tasks.complete(user, id);
	}

	@PostMapping("/tasks/{id}/reopen")
	TaskResponse reopen(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
		return tasks.reopen(user, id);
	}

	@DeleteMapping("/tasks/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
		tasks.delete(user, id);
	}

}
