package tr.com.yavuzduran.tenant;

import org.jobrunr.jobs.lambdas.JobRequestHandler;

/** Binds the job's tenant before {@link #handle} runs. All tenant-scoped job handlers extend this. */
public abstract class TenantJobHandler<T extends TenantJobRequest> implements JobRequestHandler<T> {

	@Override
	public final void run(T request) throws Exception {
		TenantContext.call(request.tenantId(), () -> {
			handle(request);
			return null;
		});
	}

	protected abstract void handle(T request) throws Exception;

}
