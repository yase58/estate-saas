package tr.com.yavuzduran.customer;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface CustomerRepository extends JpaRepository<Customer, UUID> {

	List<Customer> findByPhone(String phone);

	/** HOT/POSITIVE customers whose last contact (or creation, if never contacted) is before the cutoff. */
	@Query("select c from Customer c where c.temperature in (tr.com.yavuzduran.customer.Temperature.HOT, "
			+ "tr.com.yavuzduran.customer.Temperature.POSITIVE) and coalesce(c.lastContactAt, c.createdAt) < :cutoff "
			+ "order by coalesce(c.lastContactAt, c.createdAt)")
	List<Customer> findCooling(java.time.Instant cutoff);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select c from Customer c where c.id = :id")
	Optional<Customer> findLockedById(UUID id);

	@Query("select c from Customer c where c.phone in (select d.phone from Customer d where d.phone is not null "
			+ "group by d.phone having count(d) > 1) order by c.phone, c.createdAt")
	List<Customer> findSharingPhone();

	// Native (unnest), so the tenant is filtered explicitly in addition to RLS.
	@Query(value = "select distinct t from customers c cross join unnest(c.tags) t where c.tenant_id = :tenant order by t",
			nativeQuery = true)
	List<String> findAllTags(UUID tenant);

	@Query(value = "select distinct t from customers c cross join unnest(c.tags) t "
			+ "where c.tenant_id = :tenant and c.owner_user_id = :owner order by t", nativeQuery = true)
	List<String> findTagsOfOwner(UUID tenant, UUID owner);

	/** Customers having the tag in any letter case. */
	@Query("select c from Customer c where function('app_has_tag' as Boolean, c.tags, cast(:tag as String)) = true")
	List<Customer> findByTag(String tag);

}
