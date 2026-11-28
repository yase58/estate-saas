package tr.com.yavuzduran.pitch;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface PitchTemplateRepository extends JpaRepository<PitchTemplate, UUID> {

	List<PitchTemplate> findAllByOrderByCreatedAtAscIdAsc();

	@Query("select t from PitchTemplate t where lower(t.name) = lower(:name)")
	Optional<PitchTemplate> findByNameIgnoreCase(String name);

	/** Creates the office's first template once, even when two requests race (tenant set explicitly + RLS). */
	@Modifying
	@Query(value = "insert into pitch_templates (id, tenant_id, name, body) values (:id, :tenant, :name, :body) "
			+ "on conflict do nothing", nativeQuery = true)
	void insertIfAbsent(UUID id, UUID tenant, String name, String body);

}
