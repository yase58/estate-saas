package tr.com.yavuzduran.location.dto;

import java.util.UUID;

public record NeighbourhoodResponse(UUID id, int districtId, String name) {
}
