package tr.com.yavuzduran.listing;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface ListingImageRepository extends JpaRepository<ListingImage, UUID> {

	List<ListingImage> findByListingIdOrderByPositionAscCreatedAtAsc(UUID listingId);

	List<ListingImage> findByListingIdInOrderByPositionAscCreatedAtAsc(Collection<UUID> listingIds);

}
