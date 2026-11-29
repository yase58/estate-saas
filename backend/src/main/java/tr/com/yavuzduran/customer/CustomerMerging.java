package tr.com.yavuzduran.customer;

import java.util.UUID;

/**
 * Published inside the transaction before {@code fromCustomerId} is merged into {@code intoCustomerId} and deleted:
 * other features move their rows (history, tasks, inquiries) to the kept customer.
 */
public record CustomerMerging(UUID fromCustomerId, UUID fromOwnerUserId, UUID intoCustomerId, UUID intoOwnerUserId) {
}
