package tr.com.yavuzduran.location;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface NeighbourhoodRepository extends JpaRepository<Neighbourhood, UUID> {

	List<Neighbourhood> findByDistrictIdOrderByName(int districtId);

	List<Neighbourhood> findByIdIn(Collection<UUID> ids);

	@Query("select n from Neighbourhood n where n.districtId = :districtId and lower(n.name) = lower(:name)")
	Optional<Neighbourhood> findByName(int districtId, String name);

	/** Idempotent create; a parallel request for the same name is a no-op (tenant explicit + RLS). */
	@Modifying
	@Query(value = "insert into neighbourhoods (id, tenant_id, district_id, name) values (:id, :tenant, :district, :name) "
			+ "on conflict do nothing", nativeQuery = true)
	void insertIfAbsent(UUID id, UUID tenant, int district, String name);

}
