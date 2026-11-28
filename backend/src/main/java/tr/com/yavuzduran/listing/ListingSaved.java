package tr.com.yavuzduran.listing;

import java.util.UUID;

/** Published inside the transaction after a listing was created or changed (matching recalculates). */
public record ListingSaved(UUID listingId) {
}
