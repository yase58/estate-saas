package tr.com.yavuzduran.customer;

import java.util.Set;
import java.util.UUID;

/**
 * List filters. {@code ownerUserId} is forced to the caller for agents.
 *
 * @param query name (fuzzy) or phone digits
 */
public record CustomerFilter(String query, Set<Temperature> temperatures, Integer minScore, Integer maxScore,
		String tag, UUID ownerUserId) {
}
