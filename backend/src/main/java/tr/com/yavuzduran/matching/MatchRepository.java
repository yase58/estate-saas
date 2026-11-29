package tr.com.yavuzduran.matching;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface MatchRepository extends JpaRepository<Match, UUID> {

	List<Match> findByInquiryId(UUID inquiryId);

	List<Match> findByListingId(UUID listingId);

	List<Match> findByActiveTrueOrderByScoreDescUpdatedAtDesc();

}
