package tr.com.yavuzduran.interaction;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;

interface InteractionRepository extends JpaRepository<Interaction, UUID> {

	List<Interaction> findByCustomerIdOrderByOccurredAtDescIdDesc(UUID customerId);

	List<Interaction> findByAudioPathNotNullAndCreatedAtBeforeOrderByCreatedAt(Instant cutoff, Limit limit);

}
