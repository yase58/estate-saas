package tr.com.yavuzduran.whatsapp;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;

interface WhatsAppConnectionRepository extends JpaRepository<WhatsAppConnection, UUID> {

	Optional<WhatsAppConnection> findByUserId(UUID userId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select c from WhatsAppConnection c where c.userId = :userId")
	Optional<WhatsAppConnection> findLockedByUserId(UUID userId);

}
