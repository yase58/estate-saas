package tr.com.yavuzduran.tenant;

import java.util.UUID;
import java.util.function.Function;

import org.jobrunr.jobs.JobId;
import org.jobrunr.scheduling.JobRequestScheduler;
import org.springframework.stereotype.Component;

/** Enqueues tenant-scoped jobs for the tenant of the current request. */
@Component
public class TenantJobs {

	private final JobRequestScheduler scheduler;

	TenantJobs(JobRequestScheduler scheduler) {
		this.scheduler = scheduler;
	}

	/** @param request builds the job from the current tenant id, e.g. {@code t -> new TranscribeJob(t, id)} */
	public JobId enqueue(Function<UUID, ? extends TenantJobRequest> request) {
		return scheduler.enqueue(request.apply(TenantContext.require()));
	}

	/** For work another office must do about something of this office (shared pool, #16). */
	public JobId enqueueIn(UUID tenantId, Function<UUID, ? extends TenantJobRequest> request) {
		return scheduler.enqueue(request.apply(tenantId));
	}

}
