package tr.com.yavuzduran.matching;

import org.springframework.stereotype.Component;

import tr.com.yavuzduran.tenant.TenantJobHandler;

@Component
public class RecalculatePoolListingHandler extends TenantJobHandler<RecalculatePoolListing> {

	private final PoolMatchingService pool;

	RecalculatePoolListingHandler(PoolMatchingService pool) {
		this.pool = pool;
	}

	@Override
	protected void handle(RecalculatePoolListing job) {
		pool.recalculateListing(job.listingId());
	}

}
