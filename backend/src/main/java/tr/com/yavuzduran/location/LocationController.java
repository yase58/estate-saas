package tr.com.yavuzduran.location;

import java.util.List;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import tr.com.yavuzduran.location.dto.LocationResponse;
import tr.com.yavuzduran.location.dto.NeighbourhoodRequest;
import tr.com.yavuzduran.location.dto.NeighbourhoodResponse;

@RestController
@RequestMapping("/locations")
class LocationController {

	private final LocationService locations;

	LocationController(LocationService locations) {
		this.locations = locations;
	}

	@GetMapping("/provinces")
	List<LocationResponse> provinces() {
		return locations.provinces();
	}

	@GetMapping("/provinces/{id}/districts")
	List<LocationResponse> districts(@PathVariable int id) {
		return locations.districts(id);
	}

	@GetMapping("/districts/{id}/neighbourhoods")
	List<NeighbourhoodResponse> neighbourhoods(@PathVariable int id) {
		return locations.neighbourhoods(id);
	}

	/** Adds a neighbourhood to the office's list (or returns the one with the same name). */
	@PostMapping("/districts/{id}/neighbourhoods")
	NeighbourhoodResponse addNeighbourhood(@PathVariable int id, @Valid @RequestBody NeighbourhoodRequest request) {
		return locations.addNeighbourhood(id, request.name());
	}

}
