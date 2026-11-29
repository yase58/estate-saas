package tr.com.yavuzduran.push;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface PushSubscriptionRepository extends JpaRepository<PushSubscription, UUID> {

	List<PushSubscription> findByUserId(UUID userId);

	List<PushSubscription> findByUserIdOrderByCreatedAtDesc(UUID userId);

	Optional<PushSubscription> findByEndpoint(String endpoint);

}
