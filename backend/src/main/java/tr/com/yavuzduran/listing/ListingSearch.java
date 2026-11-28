package tr.com.yavuzduran.listing;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.springframework.stereotype.Repository;

/** Filtered, paged listing list (HQL, so the tenant filter and RLS apply). */
@Repository
class ListingSearch {

	@PersistenceContext
	private EntityManager em;

	record Result(List<Listing> items, long total) {
	}

	Result search(ListingFilter f, int page, int size) {
		var where = new StringBuilder(" where 1 = 1");
		Map<String, Object> params = new HashMap<>();
		if (f.dealType() != null) {
			where.append(" and l.dealType = :dealType");
			params.put("dealType", f.dealType());
		}
		if (f.propertyType() != null) {
			where.append(" and l.propertyType = :propertyType");
			params.put("propertyType", f.propertyType());
		}
		if (f.status() != null) {
			where.append(" and l.status = :status");
			params.put("status", f.status());
		}
		if (f.provinceId() != null) {
			where.append(" and l.provinceId = :provinceId");
			params.put("provinceId", f.provinceId());
		}
		if (f.districtId() != null) {
			where.append(" and l.districtId = :districtId");
			params.put("districtId", f.districtId());
		}
		if (f.ownerUserId() != null) {
			where.append(" and l.ownerUserId = :owner");
			params.put("owner", f.ownerUserId());
		}
		String q = f.query() == null ? "" : f.query().trim();
		if (!q.isEmpty()) {
			String title = "function('app_search_norm' as String, l.title)";
			String address = "function('app_search_norm' as String, coalesce(l.address, ''))";
			String norm = "function('app_search_norm' as String, cast(:q as String))";
			where.append(" and (" + title + " like concat('%', " + norm + ", '%') or " + address + " like concat('%', "
					+ norm + ", '%'))");
			params.put("q", q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_"));
		}
		var count = em.createQuery("select count(l) from Listing l" + where, Long.class);
		var select = em.createQuery("select l from Listing l" + where + " order by l.updatedAt desc, l.id",
				Listing.class);
		params.forEach((k, v) -> {
			count.setParameter(k, v);
			select.setParameter(k, v);
		});
		return new Result(select.setFirstResult(page * size).setMaxResults(size).getResultList(),
				count.getSingleResult());
	}

}
