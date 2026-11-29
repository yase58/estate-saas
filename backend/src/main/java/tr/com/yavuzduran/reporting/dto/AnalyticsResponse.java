package tr.com.yavuzduran.reporting.dto;

import java.util.List;
import java.util.UUID;

/**
 * Office or agent reports (#19). Counts cover the customers the caller sees (an agent: their own; an admin: the
 * office or one agent).
 *
 * @param temperatures funnel order: HOT, POSITIVE, WARM, COLD, PASSIVE
 * @param projects     customers interested in each project (by tag), most first
 * @param budgets      customers per upper budget band
 * @param agents       per agent (for an agent only themself)
 */
public record AnalyticsResponse(List<CountResponse> temperatures, List<CountResponse> projects,
		List<CountResponse> budgets, List<AgentStatsResponse> agents, PoolStatsResponse pool) {

	public record CountResponse(String key, long count) {
	}

	/**
	 * @param contacts30  history entries the agent added in the last 30 days (calls, notes, meetings, voice)
	 * @param followUps30 follow-up tasks completed in the last 30 days
	 * @param contacted30 matches marked "Görüşüldü" in the last 30 days
	 */
	public record AgentStatsResponse(UUID userId, String name, long customers, long hot, long contacts30,
			long followUps30, long overdue, long contacted30) {
	}

	public record PoolStatsResponse(long pooledListings, long pooledInquiries, long poolMatches, long requestsSent,
			long requestsReceived, long requestsAccepted) {
	}

}
