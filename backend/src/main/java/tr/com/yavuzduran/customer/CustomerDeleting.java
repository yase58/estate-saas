package tr.com.yavuzduran.customer;

import java.util.UUID;

/** Published inside the transaction just before a customer row (and its cascading rows) is deleted. */
public record CustomerDeleting(UUID customerId) {
}
