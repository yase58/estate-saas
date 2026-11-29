package tr.com.yavuzduran.customer.dto;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;

/** @param duplicateId the customer that is merged into the path's customer and then deleted */
public record MergeRequest(@NotNull UUID duplicateId) {
}
