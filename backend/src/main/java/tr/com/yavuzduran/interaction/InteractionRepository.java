package tr.com.yavuzduran.interaction;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface InteractionRepository extends JpaRepository<Interaction, UUID> {

	List<Interaction> findByCustomerIdOrderByOccurredAtDescIdDesc(UUID customerId);

	List<Interaction> findByAudioPathNotNullAndCreatedAtBeforeOrderByCreatedAt(Instant cutoff, Limit limit);

	@Modifying(flushAutomatically = true)
	@Query("update Interaction i set i.customerId = :into where i.customerId = :from")
	int moveToCustomer(UUID from, UUID into);

	/** Imported messages both customers have (the same chat imported twice) are kept once when merging. */
	@Modifying(flushAutomatically = true)
	@Query("delete from Interaction i where i.customerId = :from and i.externalKey in "
			+ "(select k.externalKey from Interaction k where k.customerId = :into and k.externalKey is not null)")
	int deleteImportedAlsoIn(UUID from, UUID into);

	@Query("select i.audioPath from Interaction i where i.customerId = :from and i.audioPath is not null "
			+ "and i.externalKey in (select k.externalKey from Interaction k where k.customerId = :into "
			+ "and k.externalKey is not null)")
	List<String> findAudioPathsOfImportedAlsoIn(UUID from, UUID into);

	@Query("select i.audioPath from Interaction i where i.customerId = :customerId and i.audioPath is not null")
	List<String> findAudioPaths(UUID customerId);

	@Query("select i.externalKey from Interaction i where i.customerId = :customerId and i.externalKey is not null")
	List<String> findExternalKeys(UUID customerId);

}
