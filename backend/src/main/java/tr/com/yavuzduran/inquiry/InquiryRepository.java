package tr.com.yavuzduran.inquiry;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface InquiryRepository extends JpaRepository<Inquiry, UUID> {

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select i from Inquiry i where i.id = :id")
	Optional<Inquiry> findLockedById(UUID id);

	List<Inquiry> findByCustomerIdOrderByCreatedAtDesc(UUID customerId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select i from Inquiry i where i.customerId = :customerId")
	List<Inquiry> findLockedByCustomerId(UUID customerId);

	List<Inquiry> findByOwnerUserIdOrderByUpdatedAtDesc(UUID ownerUserId);

	List<Inquiry> findAllByOrderByUpdatedAtDesc();

	List<Inquiry> findByStatus(InquiryStatus status);

	@Modifying(flushAutomatically = true)
	@Query("update Inquiry i set i.customerId = :into, i.ownerUserId = :owner where i.customerId = :from")
	int moveToCustomer(UUID from, UUID into, UUID owner);

}
