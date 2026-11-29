package tr.com.yavuzduran.matching;

import java.util.UUID;

import tr.com.yavuzduran.tenant.TenantJobRequest;

/** Background job: in office {@code tenantId}, match its open inquiries with another office's pooled listing. */
public record RecalculatePoolListing(UUID tenantId, UUID listingId) implements TenantJobRequest {

	@Override
	public Class<RecalculatePoolListingHandler> getJobRequestHandler() {
		return RecalculatePoolListingHandler.class;
	}

}
