package tr.com.yavuzduran.pool;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import tr.com.yavuzduran.common.Visibility;

/**
 * Another office's pooled listing as {@code pool_listings()} returns it. {@code tenantId} stays on the server; the
 * office and agent are null when the listing is POOL_MASKED; descriptions never leave the office (V18).
 */
public record PoolListing(UUID id, UUID tenantId, Visibility visibility, String dealType, String propertyType,
		String title, Integer provinceId, Integer districtId, String neighbourhoodName, BigDecimal price,
		Integer areaGross, Integer areaNet, String roomType, String floor, Integer buildingAge, String deedStatus,
		boolean mortgageEligible, String officeName, String agentName, String agentEmail,
		Instant updatedAt) {
}
