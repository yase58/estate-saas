package tr.com.yavuzduran.location.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record NeighbourhoodRequest(@NotBlank @Size(max = 80) String name) {
}
