package tr.com.yavuzduran.tenant;

import java.util.UUID;

import org.jobrunr.jobs.lambdas.JobRequest;

/**
 * A background job that works on one office's data. The tenant id is part of the serialized job, so the job runs
 * in the right tenant no matter which worker thread picks it up (ADR-0003).
 */
public interface TenantJobRequest extends JobRequest {

	UUID tenantId();

}
