package tr.com.yavuzduran.task.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * Open tasks of the caller grouped by business day (Europe/Istanbul).
 *
 * @param later due within the 7 days after tomorrow
 */
public record AgendaResponse(LocalDate today, List<TaskResponse> overdue, List<TaskResponse> todayTasks,
		List<TaskResponse> tomorrow, List<TaskResponse> later) {
}
