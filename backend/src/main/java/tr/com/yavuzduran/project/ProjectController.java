package tr.com.yavuzduran.project;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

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
import tr.com.yavuzduran.project.dto.ImageOrderRequest;
import tr.com.yavuzduran.project.dto.ProjectDescriptionRequest;
import tr.com.yavuzduran.project.dto.ProjectImageResponse;
import tr.com.yavuzduran.project.dto.ProjectRequest;
import tr.com.yavuzduran.project.dto.ProjectResponse;

@RestController
@RequestMapping("/projects")
class ProjectController {

	private final ProjectService projects;

	ProjectController(ProjectService projects) {
		this.projects = projects;
	}

	/** @param q part of the name or location */
	@GetMapping
	List<ProjectResponse> list(@RequestParam(required = false) ProjectCategory category,
			@RequestParam(required = false) String q) {
		return projects.list(category, q);
	}

	@GetMapping("/{id}")
	ProjectResponse get(@PathVariable UUID id) {
		return projects.getResponse(id);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	ProjectResponse create(@AuthenticationPrincipal CurrentUser user, @Valid @RequestBody ProjectRequest request) {
		return projects.create(user, request);
	}

	@PutMapping("/{id}")
	ProjectResponse update(@PathVariable UUID id, @Valid @RequestBody ProjectRequest request) {
		return projects.update(id, request);
	}

	@PutMapping("/{id}/description")
	ProjectResponse updateDescription(@PathVariable UUID id, @Valid @RequestBody ProjectDescriptionRequest request) {
		return projects.updateDescription(id, request.description());
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
		projects.delete(user, id);
	}

	/** Adds one picture (multipart field {@code image}: JPEG, PNG or WebP) at the end of the gallery. */
	@PostMapping(path = "/{id}/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	ProjectImageResponse addImage(@PathVariable UUID id, @RequestPart("image") MultipartFile image)
			throws IOException {
		try (var in = image.getInputStream()) {
			return projects.addImage(id, image.getSize(), in);
		}
	}

	@PutMapping("/{id}/images/order")
	List<ProjectImageResponse> reorder(@PathVariable UUID id, @Valid @RequestBody ImageOrderRequest request) {
		return projects.reorderImages(id, request.imageIds());
	}

	@GetMapping("/{id}/images/{imageId}")
	ResponseEntity<Resource> image(@PathVariable UUID id, @PathVariable UUID imageId) {
		var file = projects.imageFile(id, imageId);
		// image ids are never reused, so the browser may keep the file
		return ResponseEntity.ok()
			.contentType(MediaType.parseMediaType(file.contentType()))
			.cacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePrivate())
			.body(new FileSystemResource(file.file()));
	}

	@DeleteMapping("/{id}/images/{imageId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void deleteImage(@PathVariable UUID id, @PathVariable UUID imageId) {
		projects.deleteImage(id, imageId);
	}

}
