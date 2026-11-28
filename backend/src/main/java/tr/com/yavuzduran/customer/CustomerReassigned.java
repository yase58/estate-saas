package tr.com.yavuzduran.customer;

import java.util.UUID;

/** Published inside the transaction when the office admin hands a customer to another agent. */
public record CustomerReassigned(UUID customerId, UUID fromUserId, UUID toUserId) {
}
