package tr.com.yavuzduran.auth;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

	@Modifying
	@Query("update RefreshToken t set t.revokedAt = :now where t.userId = :userId and t.revokedAt is null")
	int revokeAllOfUser(UUID userId, Instant now);

	/** Atomic compare-and-set: 1 when this call revoked the token, 0 when it was already revoked (reuse). */
	@Modifying
	@Query("update RefreshToken t set t.revokedAt = :now where t.id = :id and t.revokedAt is null")
	int revokeIfActive(UUID id, Instant now);

	/** Every session of the current office (RLS scopes the update to it). */
	@Modifying
	@Query("update RefreshToken t set t.revokedAt = :now where t.revokedAt is null")
	int revokeAll(Instant now);

}
