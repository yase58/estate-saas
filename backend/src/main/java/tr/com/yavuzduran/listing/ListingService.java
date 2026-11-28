package tr.com.yavuzduran.listing;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.common.BadRequestException;
import tr.com.yavuzduran.common.ForbiddenException;
import tr.com.yavuzduran.common.NotFoundException;
import tr.com.yavuzduran.common.PhoneNumbers;
import tr.com.yavuzduran.listing.dto.ListingImageResponse;
import tr.com.yavuzduran.listing.dto.ListingListResponse;
import tr.com.yavuzduran.listing.dto.ListingRequest;
import tr.com.yavuzduran.listing.dto.ListingResponse;
import tr.com.yavuzduran.location.LocationService;
import tr.com.yavuzduran.location.dto.LocationNamesResponse;
import tr.com.yavuzduran.storage.FileStorage;
import tr.com.yavuzduran.storage.ImageUploads;
import tr.com.yavuzduran.user.User;
import tr.com.yavuzduran.user.UserService;
import tr.com.yavuzduran.voice.SubjectType;
import tr.com.yavuzduran.voice.SubjectVoiceNoteService;

/**
 * Listings of the office (#9). Everyone in the office sees them (they are the office's stock for matching); the
 * responsible agent and the office admin change them. Tenant isolation comes from Hibernate + RLS.
 */
@Service
public class ListingService {

	static final int MAX_IMAGES = 40;

	private final ListingRepository listings;

	private final ListingImageRepository images;

	private final ListingSearch search;

	private final LocationService locations;

	private final UserService users;

	private final PhoneNumbers phones;

	private final ImageUploads uploads;

	private final FileStorage storage;

	private final SubjectVoiceNoteService voiceNotes;

	private final ApplicationEventPublisher events;

	ListingService(ListingRepository listings, ListingImageRepository images, ListingSearch search,
			LocationService locations, UserService users, PhoneNumbers phones, ImageUploads uploads,
			FileStorage storage, SubjectVoiceNoteService voiceNotes, ApplicationEventPublisher events) {
		this.events = events;
		this.listings = listings;
		this.images = images;
		this.search = search;
		this.locations = locations;
		this.users = users;
		this.phones = phones;
		this.uploads = uploads;
		this.storage = storage;
		this.voiceNotes = voiceNotes;
	}

	@Transactional(readOnly = true)
	public ListingListResponse search(CurrentUser user, ListingFilter filter, int page, int size) {
		var result = search.search(filter, page, size);
		return new ListingListResponse(responses(user, result.items()), result.total(), page, size);
	}

	@Transactional(readOnly = true)
	public ListingResponse getResponse(CurrentUser user, UUID id) {
		return responses(user, List.of(get(id))).getFirst();
	}

	/** For other features (matching): a listing of the current office, otherwise 404. */
	@Transactional(readOnly = true)
	public Listing get(UUID id) {
		return listings.findById(id).orElseThrow(() -> new NotFoundException("İlan bulunamadı"));
	}

	/** For other features: listings of the current office by id (missing ones are skipped). */
	@Transactional(readOnly = true)
	public List<Listing> getAll(java.util.Collection<UUID> ids) {
		return listings.findAllById(ids);
	}

	/** For other features: cover image URL (relative to the API root) per listing that has pictures. */
	@Transactional(readOnly = true)
	public Map<UUID, String> coverUrls(java.util.Collection<UUID> listingIds) {
		Map<UUID, String> covers = new java.util.HashMap<>();
		if (!listingIds.isEmpty()) {
			images.findByListingIdInOrderByPositionAscCreatedAtAsc(listingIds)
				.forEach(i -> covers.putIfAbsent(i.getListingId(), ListingImageResponse.of(i).url()));
		}
		return covers;
	}

	/** For matching (#11): every listing of the office with this status. */
	@Transactional(readOnly = true)
	public List<Listing> withStatus(ListingStatus status) {
		return search.search(new ListingFilter(null, null, null, status, null, null, null), 0, 10_000).items();
	}

	@Transactional
	public ListingResponse create(CurrentUser user, ListingRequest request) {
		var listing = new Listing(resolveOwner(user, request.ownerUserId(), user.userId()));
		apply(listing, request);
		listings.saveAndFlush(listing);
		events.publishEvent(new ListingSaved(listing.getId()));
		return getResponseOf(user, listing);
	}

	@Transactional
	public ListingResponse update(CurrentUser user, UUID id, ListingRequest request) {
		var listing = editable(user, id);
		listing.assignTo(resolveOwner(user, request.ownerUserId(), listing.getOwnerUserId()));
		apply(listing, request);
		listings.flush();
		events.publishEvent(new ListingSaved(listing.getId()));
		return getResponseOf(user, listing);
	}

	@Transactional
	public ListingResponse updateDescription(CurrentUser user, UUID id, String description) {
		var listing = editable(user, id);
		listing.replaceDescription(description);
		return getResponseOf(user, listing);
	}

	@Transactional
	public void delete(CurrentUser user, UUID id) {
		var listing = listings.findLockedById(id).orElseThrow(() -> new NotFoundException("İlan bulunamadı"));
		checkEditable(user, listing);
		var files = images.findByListingIdOrderByPositionAscCreatedAtAsc(id)
			.stream()
			.map(ListingImage::getPath)
			.toList();
		voiceNotes.deleteFor(SubjectType.LISTING, id);
		listings.delete(listing);
		uploads.deleteAfterCommit(files);
	}

	@Transactional
	public ListingImageResponse addImage(CurrentUser user, UUID listingId, long size, InputStream content) {
		var listing = listings.findLockedById(listingId).orElseThrow(() -> new NotFoundException("İlan bulunamadı"));
		checkEditable(user, listing);
		var current = images.findByListingIdOrderByPositionAscCreatedAtAsc(listingId);
		if (current.size() >= MAX_IMAGES) {
			throw new BadRequestException("Bir ilana en fazla " + MAX_IMAGES + " görsel eklenebilir");
		}
		int position = current.stream().mapToInt(ListingImage::getPosition).max().orElse(-1) + 1;
		var image = new ListingImage(listingId, position);
		var stored = uploads.store("listings/" + listingId, image.getId(), size, content);
		image.attach(stored.path(), stored.contentType(), size);
		return ListingImageResponse.of(images.save(image));
	}

	@Transactional
	public List<ListingImageResponse> reorderImages(CurrentUser user, UUID listingId, List<UUID> order) {
		editable(user, listingId);
		var current = images.findByListingIdOrderByPositionAscCreatedAtAsc(listingId);
		Set<UUID> ids = current.stream().map(ListingImage::getId).collect(Collectors.toSet());
		if (order.size() != current.size() || !ids.equals(new HashSet<>(order))) {
			throw new BadRequestException("Sıralama ilanın tüm görsellerini bir kez içermeli");
		}
		Map<UUID, ListingImage> byId = current.stream().collect(Collectors.toMap(ListingImage::getId, i -> i));
		var result = new ArrayList<ListingImageResponse>();
		for (int i = 0; i < order.size(); i++) {
			var image = byId.get(order.get(i));
			image.moveTo(i);
			result.add(ListingImageResponse.of(image));
		}
		return result;
	}

	@Transactional
	public void deleteImage(CurrentUser user, UUID listingId, UUID imageId) {
		editable(user, listingId);
		var image = image(listingId, imageId);
		images.delete(image);
		uploads.deleteAfterCommit(List.of(image.getPath()));
	}

	@Transactional(readOnly = true)
	public ImageFile imageFile(UUID listingId, UUID imageId) {
		var image = image(listingId, imageId);
		Path file = storage.resolve(image.getPath());
		if (!Files.isRegularFile(file)) {
			throw new NotFoundException("Görsel bulunamadı");
		}
		return new ImageFile(file, image.getContentType());
	}

	/** For the voice subject: may this user add recordings (= edit)? Locks the row. */
	@Transactional
	public void lockEditable(CurrentUser user, UUID id) {
		var listing = listings.findLockedById(id).orElseThrow(() -> new NotFoundException("İlan bulunamadı"));
		checkEditable(user, listing);
	}

	@Transactional
	public void appendBlock(UUID id, String block) {
		listings.findById(id).ifPresent(l -> l.appendBlock(block));
	}

	private ListingImage image(UUID listingId, UUID imageId) {
		return images.findById(imageId)
			.filter(i -> i.getListingId().equals(listingId))
			.orElseThrow(() -> new NotFoundException("Görsel bulunamadı"));
	}

	private Listing editable(CurrentUser user, UUID id) {
		var listing = get(id);
		checkEditable(user, listing);
		return listing;
	}

	private static void checkEditable(CurrentUser user, Listing listing) {
		if (!canEdit(user, listing)) {
			throw new ForbiddenException("Bu ilanı yalnızca sorumlu danışmanı ya da ofis yöneticisi değiştirebilir");
		}
	}

	private static boolean canEdit(CurrentUser user, Listing listing) {
		return user.isOfficeAdmin() || listing.getOwnerUserId().equals(user.userId());
	}

	private UUID resolveOwner(CurrentUser user, UUID requested, UUID fallback) {
		if (requested == null || requested.equals(fallback)) {
			return fallback;
		}
		if (!user.isOfficeAdmin()) {
			throw new ForbiddenException("İlanı başka bir danışmana yalnızca ofis yöneticisi atayabilir");
		}
		return users.find(requested)
			.filter(User::isActive)
			.map(User::getId)
			.orElseThrow(() -> new BadRequestException("Atanacak danışman bulunamadı"));
	}

	private void apply(Listing listing, ListingRequest r) {
		locations.validate(r.provinceId(), r.districtId() == null ? List.of() : List.of(r.districtId()),
				r.neighbourhoodId() == null ? List.of() : List.of(r.neighbourhoodId()));
		if (r.areaGross() != null && r.areaNet() != null && r.areaNet() > r.areaGross()) {
			throw new BadRequestException("Net alan brüt alandan büyük olamaz");
		}
		listing.update(new Listing.Details(r.dealType(), r.propertyType(), r.title().trim(), r.status(),
				blankToNull(r.contactName()), phones.normalize(r.contactPhone()), blankToNull(r.source()),
				r.provinceId(), r.districtId(), r.neighbourhoodId(), blankToNull(r.address()), r.price(),
				r.areaGross(), r.areaNet(), blankToNull(r.roomType()) == null ? null : r.roomType().replaceAll("\\s+", ""),
				blankToNull(r.floor()), r.buildingAge(), r.deedStatus(),
				r.facades() == null ? List.of() : r.facades(), r.mortgageEligible()));
	}

	private ListingResponse getResponseOf(CurrentUser user, Listing listing) {
		return responses(user, List.of(listing)).getFirst();
	}

	private List<ListingResponse> responses(CurrentUser user, List<Listing> found) {
		if (found.isEmpty()) {
			return List.of();
		}
		Map<UUID, List<ListingImageResponse>> gallery = images
			.findByListingIdInOrderByPositionAscCreatedAtAsc(found.stream().map(Listing::getId).toList())
			.stream()
			.collect(Collectors.groupingBy(ListingImage::getListingId,
					Collectors.mapping(ListingImageResponse::of, Collectors.toList())));
		Map<UUID, String> names = users.list().stream().collect(Collectors.toMap(User::getId, User::getFullName));
		Map<UUID, String> hoods = locations.neighbourhoodNames(
				found.stream().map(Listing::getNeighbourhoodId).filter(java.util.Objects::nonNull).toList());
		return found.stream()
			.map(l -> new ListingResponse(l.getId(), l.getOwnerUserId(), names.get(l.getOwnerUserId()),
					l.getDealType(), l.getPropertyType(), l.getTitle(), l.getStatus(), l.getContactName(),
					l.getContactPhone(), l.getSource(), l.getProvinceId(), l.getDistrictId(), l.getNeighbourhoodId(),
					new LocationNamesResponse(locations.provinceName(l.getProvinceId()),
							locations.districtName(l.getDistrictId()), hoods.get(l.getNeighbourhoodId())),
					l.getAddress(), l.getPrice(), l.getAreaGross(), l.getAreaNet(), l.getRoomType(), l.getFloor(),
					l.getBuildingAge(), l.getDeedStatus(), l.getFacades(), l.isMortgageEligible(),
					l.getDescription(), gallery.getOrDefault(l.getId(), List.of()), canEdit(user, l),
					l.getCreatedAt(), l.getUpdatedAt()))
			.toList();
	}

	private static String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}

	public record ImageFile(Path file, String contentType) {
	}

}
