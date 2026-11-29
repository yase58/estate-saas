package tr.com.yavuzduran.matching;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface PoolMatchRepository extends JpaRepository<PoolMatch, UUID> {

	List<PoolMatch> findByInquiryId(UUID inquiryId);

	List<PoolMatch> findByListingId(UUID listingId);

	List<PoolMatch> findAllByOrderByScoreDesc();

	List<PoolMatch> findByActiveTrueOrderByScoreDescUpdatedAtDesc();

	long countByActiveTrueAndStatusAndCreatedAtAfter(MatchStatus status, Instant after);

}
