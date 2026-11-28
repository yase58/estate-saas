package tr.com.yavuzduran.customer;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * List filters. {@code ownerUserId} is forced to the caller for agents.
 *
 * @param query     name (fuzzy) or phone digits
 * @param anyOfTags customers having at least one of these tags (names of a project category); empty matches none
 */
public record CustomerFilter(String query, Set<Temperature> temperatures, Integer minScore, Integer maxScore,
		String tag, List<String> anyOfTags, UUID ownerUserId) {
}
