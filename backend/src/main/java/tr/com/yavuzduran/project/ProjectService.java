package tr.com.yavuzduran.project;

import java.io.IOException;
import java.io.InputStream;
import java.io.SequenceInputStream;
import java.io.ByteArrayInputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.common.BadRequestException;
import tr.com.yavuzduran.common.ConflictException;
import tr.com.yavuzduran.common.ForbiddenException;
import tr.com.yavuzduran.common.NotFoundException;
import tr.com.yavuzduran.project.dto.ProjectImageResponse;
import tr.com.yavuzduran.project.dto.ProjectRequest;
import tr.com.yavuzduran.project.dto.ProjectResponse;
import tr.com.yavuzduran.storage.FileStorage;
import tr.com.yavuzduran.storage.ImageFormat;
import tr.com.yavuzduran.voice.SubjectType;
import tr.com.yavuzduran.voice.SubjectVoiceNoteService;

/**
 * Projects of the current office (#7). Every member of the office sees and edits them; only the office admin
 * deletes. Tenant isolation comes from Hibernate + RLS.
 */
@Service
public class ProjectService {

	static final long MAX_IMAGE_BYTES = 15L * 1024 * 1024;

	static final int MAX_IMAGES = 40;

	private static final Locale TR = Locale.forLanguageTag("tr");

	private final ProjectRepository projects;

	private final ProjectImageRepository images;

	private final FileStorage storage;

	private final ApplicationEventPublisher events;

	private final SubjectVoiceNoteService voiceNotes;

	ProjectService(ProjectRepository projects, ProjectImageRepository images, FileStorage storage,
			ApplicationEventPublisher events, SubjectVoiceNoteService voiceNotes) {
		this.voiceNotes = voiceNotes;
		this.projects = projects;
		this.images = images;
		this.storage = storage;
		this.events = events;
	}

	@Transactional(readOnly = true)
	public List<ProjectResponse> list(ProjectCategory category, String query) {
		var found = category == null ? projects.findAllByOrderByName() : projects.findByCategoryOrderByName(category);
		String q = query == null ? "" : query.trim().toLowerCase(TR);
		if (!q.isEmpty()) {
			found = found.stream()
				.filter(p -> p.getName().toLowerCase(TR).contains(q)
						|| (p.getLocation() != null && p.getLocation().toLowerCase(TR).contains(q)))
				.toList();
		}
		Map<UUID, List<ProjectImageResponse>> gallery = images
			.findByProjectIdInOrderByPositionAscCreatedAtAsc(found.stream().map(Project::getId).toList())
			.stream()
			.collect(Collectors.groupingBy(ProjectImage::getProjectId,
					Collectors.mapping(ProjectImageResponse::of, Collectors.toList())));
		return found.stream().map(p -> ProjectResponse.of(p, gallery.getOrDefault(p.getId(), List.of()))).toList();
	}

	/** Names of the office's projects, optionally of one category (customer filter, pitch templates). */
	@Transactional(readOnly = true)
	public List<String> names(ProjectCategory category) {
		var found = category == null ? projects.findAllByOrderByName() : projects.findByCategoryOrderByName(category);
		return found.stream().map(Project::getName).toList();
	}

	@Transactional(readOnly = true)
	public ProjectResponse getResponse(UUID id) {
		return response(get(id));
	}

	/** For other features: the project of the current office, otherwise 404. */
	@Transactional(readOnly = true)
	public Project get(UUID id) {
		return projects.findById(id).orElseThrow(() -> new NotFoundException("Proje bulunamadı"));
	}

	@Transactional
	public ProjectResponse create(CurrentUser user, ProjectRequest request) {
		var project = new Project(user.userId(), request.name().trim());
		apply(project, request);
		return response(projects.save(project));
	}

	@Transactional
	public ProjectResponse update(UUID id, ProjectRequest request) {
		var project = get(id);
		String oldName = project.getName();
		apply(project, request);
		if (!oldName.equals(project.getName())) {
			events.publishEvent(new ProjectRenamed(oldName, project.getName()));
		}
		return response(project);
	}

	@Transactional
	public ProjectResponse updateDescription(UUID id, String description) {
		var project = get(id);
		project.replaceDescription(description);
		return response(project);
	}

	@Transactional
	public void delete(CurrentUser user, UUID id) {
		if (!user.isOfficeAdmin()) {
			throw new ForbiddenException("Projeyi yalnızca ofis yöneticisi silebilir");
		}
		// lock: a parallel voice note or image upload waits, then finds the project gone
		var project = projects.findLockedById(id).orElseThrow(() -> new NotFoundException("Proje bulunamadı"));
		List<String> files = images.findByProjectIdOrderByPositionAscCreatedAtAsc(id)
			.stream()
			.map(ProjectImage::getPath)
			.toList();
		voiceNotes.deleteFor(SubjectType.PROJECT, id);
		projects.delete(project);
		deleteFilesAfterCommit(files);
	}

	@Transactional
	public ProjectImageResponse addImage(UUID projectId, long size, InputStream content) {
		// row lock: parallel uploads must not pass the limit or share a position
		projects.findLockedById(projectId).orElseThrow(() -> new NotFoundException("Proje bulunamadı"));
		if (size <= 0 || size > MAX_IMAGE_BYTES) {
			throw new BadRequestException("Görsel boş ya da çok büyük (en fazla 15 MB)");
		}
		long count = images.countByProjectId(projectId);
		if (count >= MAX_IMAGES) {
			throw new BadRequestException("Bir projeye en fazla " + MAX_IMAGES + " görsel eklenebilir");
		}
		byte[] header;
		try {
			header = content.readNBytes(ImageFormat.HEADER_LENGTH);
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
		ImageFormat format = ImageFormat.detect(header)
			.orElseThrow(() -> new BadRequestException("Yalnızca JPEG, PNG ya da WebP görseller yüklenebilir"));
		int position = images.findByProjectIdOrderByPositionAscCreatedAtAsc(projectId)
			.stream()
			.mapToInt(ProjectImage::getPosition)
			.max()
			.orElse(-1) + 1;
		var image = new ProjectImage(projectId, position);
		String path = storage.save("projects/" + projectId, image.getId() + "." + format.extension(),
				new SequenceInputStream(new ByteArrayInputStream(header), content));
		registerCleanupOnRollback(path);
		image.attach(path, format.contentType(), size);
		return ProjectImageResponse.of(images.save(image));
	}

	@Transactional
	public List<ProjectImageResponse> reorderImages(UUID projectId, List<UUID> order) {
		get(projectId);
		var current = images.findByProjectIdOrderByPositionAscCreatedAtAsc(projectId);
		var currentIds = current.stream().map(ProjectImage::getId).collect(Collectors.toSet());
		if (order.size() != current.size() || !currentIds.equals(new HashSet<>(order))) {
			throw new BadRequestException("Sıralama projenin tüm görsellerini bir kez içermeli");
		}
		var byId = current.stream().collect(Collectors.toMap(ProjectImage::getId, i -> i));
		var result = new ArrayList<ProjectImageResponse>();
		for (int i = 0; i < order.size(); i++) {
			var image = byId.get(order.get(i));
			image.moveTo(i);
			result.add(ProjectImageResponse.of(image));
		}
		return result;
	}

	@Transactional
	public void deleteImage(UUID projectId, UUID imageId) {
		var image = image(projectId, imageId);
		images.delete(image);
		deleteFilesAfterCommit(List.of(image.getPath()));
	}

	@Transactional(readOnly = true)
	public ImageFile imageFile(UUID projectId, UUID imageId) {
		var image = image(projectId, imageId);
		Path file = storage.resolve(image.getPath());
		if (!Files.isRegularFile(file)) {
			throw new NotFoundException("Görsel bulunamadı");
		}
		return new ImageFile(file, image.getContentType());
	}

	private ProjectImage image(UUID projectId, UUID imageId) {
		return images.findById(imageId)
			.filter(i -> i.getProjectId().equals(projectId))
			.orElseThrow(() -> new NotFoundException("Görsel bulunamadı"));
	}

	private ProjectResponse response(Project p) {
		return ProjectResponse.of(p, images.findByProjectIdOrderByPositionAscCreatedAtAsc(p.getId())
			.stream()
			.map(ProjectImageResponse::of)
			.toList());
	}

	private void apply(Project project, ProjectRequest r) {
		String name = r.name().trim().replaceAll("\\s+", " ");
		projects.findByNameIgnoreCase(name)
			.filter(other -> !other.getId().equals(project.getId()))
			.ifPresent(other -> {
				throw new ConflictException("Bu adla bir proje zaten var");
			});
		project.updateDetails(name, r.category(), blankToNull(r.location()), normalizeRoomTypes(r.roomTypes()),
				r.priceMin(), r.priceMax(), blankToNull(r.paymentPlan()), r.deliveryDate(),
				blankToNull(r.highlights()));
	}

	/** "2+1 " and "2 + 1" become "2+1"; duplicates are dropped, order kept. */
	static List<String> normalizeRoomTypes(List<String> roomTypes) {
		if (roomTypes == null) {
			return List.of();
		}
		var unique = new LinkedHashSet<String>();
		for (String type : roomTypes) {
			if (type != null && !type.isBlank()) {
				unique.add(type.replaceAll("\\s+", ""));
			}
		}
		return List.copyOf(unique);
	}

	private void deleteFilesAfterCommit(List<String> files) {
		if (files.isEmpty()) {
			return;
		}
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCommit() {
				files.forEach(f -> {
					try {
						storage.delete(f);
					}
					catch (RuntimeException ignored) {
						// a leftover file is harmless, a dangling row is not
					}
				});
			}
		});
	}

	private void registerCleanupOnRollback(String path) {
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCompletion(int status) {
				if (status == STATUS_ROLLED_BACK) {
					storage.delete(path);
				}
			}
		});
	}

	private static String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}

	public record ImageFile(Path file, String contentType) {
	}

}
