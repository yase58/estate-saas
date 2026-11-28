package tr.com.yavuzduran.listing;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.listing.dto.ListingDescriptionRequest;
import tr.com.yavuzduran.listing.dto.ListingImageOrderRequest;
import tr.com.yavuzduran.listing.dto.ListingImageResponse;
import tr.com.yavuzduran.listing.dto.ListingListResponse;
import tr.com.yavuzduran.listing.dto.ListingRequest;
import tr.com.yavuzduran.listing.dto.ListingResponse;

@RestController
@RequestMapping("/listings")
class ListingController {

	private final ListingService listings;

	ListingController(ListingService listings) {
		this.listings = listings;
	}

	/**
	 * @param q     part of the title or address
	 * @param mine  only the caller's own listings
	 */
	@GetMapping
	ListingListResponse list(@AuthenticationPrincipal CurrentUser user, @RequestParam(required = false) String q,
			@RequestParam(required = false) DealType dealType,
			@RequestParam(required = false) PropertyType propertyType,
			@RequestParam(required = false) ListingStatus status,
			@RequestParam(required = false) Integer provinceId, @RequestParam(required = false) Integer districtId,
			@RequestParam(defaultValue = "false") boolean mine, @RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "30") @Min(1) @Max(100) int size) {
		return listings.search(user, new ListingFilter(q, dealType, propertyType, status, provinceId, districtId,
				mine ? user.userId() : null), page, size);
	}

	@GetMapping("/{id}")
	ListingResponse get(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
		return listings.getResponse(user, id);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	ListingResponse create(@AuthenticationPrincipal CurrentUser user, @Valid @RequestBody ListingRequest request) {
		return listings.create(user, request);
	}

	@PutMapping("/{id}")
	ListingResponse update(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
			@Valid @RequestBody ListingRequest request) {
		return listings.update(user, id, request);
	}

	@PutMapping("/{id}/description")
	ListingResponse updateDescription(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
			@Valid @RequestBody ListingDescriptionRequest request) {
		return listings.updateDescription(user, id, request.description());
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
		listings.delete(user, id);
	}

	/** Adds one picture (multipart field {@code image}: JPEG, PNG or WebP). */
	@PostMapping(path = "/{id}/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	ListingImageResponse addImage(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
			@RequestPart("image") MultipartFile image) throws IOException {
		try (var in = image.getInputStream()) {
			return listings.addImage(user, id, image.getSize(), in);
		}
	}

	@PutMapping("/{id}/images/order")
	List<ListingImageResponse> reorder(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
			@Valid @RequestBody ListingImageOrderRequest request) {
		return listings.reorderImages(user, id, request.imageIds());
	}

	@GetMapping("/{id}/images/{imageId}")
	ResponseEntity<Resource> image(@PathVariable UUID id, @PathVariable UUID imageId) {
		var file = listings.imageFile(id, imageId);
		return ResponseEntity.ok()
			.contentType(MediaType.parseMediaType(file.contentType()))
			.cacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePrivate())
			.body(new FileSystemResource(file.file()));
	}

	@DeleteMapping("/{id}/images/{imageId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void deleteImage(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id, @PathVariable UUID imageId) {
		listings.deleteImage(user, id, imageId);
	}

}
