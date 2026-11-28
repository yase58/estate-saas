package tr.com.yavuzduran.customer;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.springframework.stereotype.Repository;

/**
 * Filtered, paged customer list. Plain HQL, so Hibernate's tenant filter applies (and RLS underneath).
 * Names are matched fuzzily with {@code pg_trgm}; input that looks like a phone number is matched on digits.
 */
@Repository
class CustomerSearch {

	private static final Pattern PHONE_LIKE = Pattern.compile("[0-9+()\\s-]{3,}");

	private static final double NAME_SIMILARITY = 0.35;

	@PersistenceContext
	private EntityManager em;

	record Result(List<Customer> items, long total) {
	}

	Result search(CustomerFilter filter, int page, int size) {
		var where = new StringBuilder(" where 1 = 1");
		Map<String, Object> params = new HashMap<>();
		String order = " order by c.updatedAt desc, c.id";

		if (filter.ownerUserId() != null) {
			where.append(" and c.ownerUserId = :owner");
			params.put("owner", filter.ownerUserId());
		}
		if (filter.temperatures() != null && !filter.temperatures().isEmpty()) {
			where.append(" and c.temperature in :temperatures");
			params.put("temperatures", filter.temperatures());
		}
		if (filter.minScore() != null) {
			where.append(" and c.score >= :minScore");
			params.put("minScore", filter.minScore().shortValue());
		}
		if (filter.maxScore() != null) {
			where.append(" and c.score <= :maxScore");
			params.put("maxScore", filter.maxScore().shortValue());
		}
		if (filter.tag() != null && !filter.tag().isBlank()) {
			// app_has_tag: case-insensitive element match (V7)
			where.append(" and function('app_has_tag' as Boolean, c.tags, cast(:tag as String)) = true");
			params.put("tag", filter.tag().trim());
		}
		if (filter.anyOfTags() != null) {
			if (filter.anyOfTags().isEmpty()) {
				where.append(" and 1 = 0");
			}
			else {
				var any = new StringBuilder();
				for (int i = 0; i < filter.anyOfTags().size(); i++) {
					any.append(i == 0 ? "" : " or ").append("function('app_has_tag' as Boolean, c.tags, cast(:anyTag" + i + " as String)) = true");
					params.put("anyTag" + i, filter.anyOfTags().get(i));
				}
				where.append(" and (").append(any).append(")");
			}
		}
		String query = filter.query() == null ? "" : filter.query().trim();
		if (!query.isEmpty()) {
			String digits = query.replaceAll("\\D", "");
			if (PHONE_LIKE.matcher(query).matches() && digits.length() >= 3) {
				// "0532 123" -> "532123": stored numbers are +90532..., so a national leading 0 never matches
				where.append(" and c.phone like :phone");
				params.put("phone", "%" + (digits.startsWith("0") ? digits.substring(1) : digits) + "%");
			}
			else {
				// app_search_norm: lower-case, accents removed, Turkish I/ı/İ folded to i (V4 migration)
				String norm = "function('app_search_norm' as String, c.fullName)";
				String q = "function('app_search_norm' as String, cast(:q as String))";
				String sim = "function('word_similarity' as Double, " + q + ", " + norm + ")";
				where.append(" and (" + norm + " like concat('%', " + q + ", '%') or " + sim
						+ " > " + NAME_SIMILARITY + ")");
				params.put("q", escapeLike(query));
				order = " order by " + sim + " desc, c.updatedAt desc, c.id";
			}
		}

		var count = em.createQuery("select count(c) from Customer c" + where, Long.class);
		var select = em.createQuery("select c from Customer c" + where + order, Customer.class);
		params.forEach((k, v) -> {
			count.setParameter(k, v);
			select.setParameter(k, v);
		});
		long total = count.getSingleResult();
		List<Customer> items = select.setFirstResult(page * size).setMaxResults(size).getResultList();
		return new Result(items, total);
	}

	private static String escapeLike(String value) {
		return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
	}

}
