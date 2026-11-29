package tr.com.yavuzduran.briefing.dto;

import java.time.LocalDate;
import java.util.List;

import tr.com.yavuzduran.matching.dto.MatchResponse;
import tr.com.yavuzduran.matching.dto.PoolMatchResponse;
import tr.com.yavuzduran.task.dto.TaskResponse;

/**
 * The morning summary (#18): today's calls, overdue follow-ups, cooling hot customers and new matches.
 *
 * @param coolingAfterDays the office's setting the cooling list uses
 * @param coolingTotal     all cooling customers (the list shows the first ten)
 * @param newMatchTotal    all new matches, own and from the pool (the lists show the first ten each)
 */
public record BriefingResponse(LocalDate date, List<TaskResponse> today, List<TaskResponse> overdue,
		List<CoolingCustomerResponse> cooling, int coolingAfterDays, int coolingTotal, List<MatchResponse> newMatches,
		List<PoolMatchResponse> newPoolMatches, int newMatchTotal) {

	public boolean isEmpty() {
		return today.isEmpty() && overdue.isEmpty() && coolingTotal == 0 && newMatchTotal == 0;
	}

}
