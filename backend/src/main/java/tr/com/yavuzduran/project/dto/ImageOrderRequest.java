package tr.com.yavuzduran.project.dto;

import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.NotNull;

/** All image ids of the project in the new order. */
public record ImageOrderRequest(@NotNull List<@NotNull UUID> imageIds) {
}
