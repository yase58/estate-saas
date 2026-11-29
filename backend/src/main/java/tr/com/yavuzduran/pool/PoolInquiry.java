package tr.com.yavuzduran.pool;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import tr.com.yavuzduran.common.Visibility;

/** Another office's pooled inquiry: what is searched for, never the customer. */
public record PoolInquiry(UUID id, UUID tenantId, Visibility visibility, String dealType, String propertyType,
		Integer provinceId, List<Integer> districtIds, Integer areaMin, Integer areaMax, List<String> roomTypes,
		BigDecimal budgetMin, BigDecimal budgetMax, boolean mortgage, String officeName, String agentName,
		String agentEmail, Instant updatedAt) {
}
