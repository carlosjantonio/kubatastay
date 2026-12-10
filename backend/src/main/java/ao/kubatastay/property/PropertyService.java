package ao.kubatastay.property;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import ao.kubatastay.common.web.ApiException;
import ao.kubatastay.property.PropertyResponse.PhotoResponse;
import ao.kubatastay.property.PropertyResponse.RoomTypeResponse;

@Service
public class PropertyService {

	static final long MAX_PHOTO_BYTES = 10L * 1024 * 1024;

	private static final Logger log = LoggerFactory.getLogger(PropertyService.class);

	private final PropertyRepository properties;

	private final PhotoStorage storage;

	private final RoomTypeBookings bookings;

	private final ApplicationEventPublisher events;

	PropertyService(PropertyRepository properties, PhotoStorage storage, RoomTypeBookings bookings,
			ApplicationEventPublisher events) {
		this.properties = properties;
		this.storage = storage;
		this.bookings = bookings;
		this.events = events;
	}

	// Owner

	@Transactional
	public PropertyResponse create(UUID ownerId, PropertyRequest request) {
		return PropertyResponse.from(properties.save(new Property(ownerId, request)));
	}

	@Transactional(readOnly = true)
	public List<PropertyResponse> listMine(UUID ownerId) {
		return properties.findByOwnerIdOrderByCreatedAtDesc(ownerId).stream().map(PropertyResponse::from).toList();
	}

	@Transactional(readOnly = true)
	public PropertyResponse getMine(UUID ownerId, UUID propertyId) {
		return PropertyResponse.from(owned(ownerId, propertyId));
	}

	@Transactional
	public PropertyResponse update(UUID ownerId, UUID propertyId, PropertyRequest request) {
		Property property = owned(ownerId, propertyId);
		property.update(request);
		return PropertyResponse.from(property);
	}

	@Transactional
	public void delete(UUID ownerId, UUID propertyId) {
		Property property = owned(ownerId, propertyId);
		if (!property.isDeletable()) {
			throw ApiException.conflict("property.status.notDeletable",
					"Only drafts and rejected listings can be deleted");
		}
		List<String> keys = property.getPhotos().stream().map(PropertyPhoto::getStorageKey).toList();
		properties.delete(property);
		keys.forEach(this::deleteQuietly);
	}

	@Transactional
	public PropertyResponse submitForReview(UUID ownerId, UUID propertyId) {
		Property property = owned(ownerId, propertyId);
		property.submitForReview();
		return PropertyResponse.from(property);
	}

	@Transactional
	public RoomTypeResponse addRoomType(UUID ownerId, UUID propertyId, RoomTypeRequest request) {
		return RoomTypeResponse.from(owned(ownerId, propertyId).addRoomType(request));
	}

	@Transactional
	public RoomTypeResponse updateRoomType(UUID ownerId, UUID propertyId, UUID roomTypeId, RoomTypeRequest request) {
		RoomType roomType = owned(ownerId, propertyId).findRoomType(roomTypeId).orElseThrow(PropertyService::notFound);
		if (request.unitCount() < roomType.getUnitCount()) {
			properties.findAndLock(propertyId);
			int booked = bookings.mostRoomsBooked(propertyId, roomTypeId);
			if (request.unitCount() < booked) {
				throw ApiException.conflict("property.roomType.booked", booked + " rooms are already booked on one night");
			}
		}
		roomType.update(request);
		return RoomTypeResponse.from(roomType);
	}

	@Transactional
	public void deleteRoomType(UUID ownerId, UUID propertyId, UUID roomTypeId) {
		Property property = owned(ownerId, propertyId);
		if (bookings.hasBookings(roomTypeId)) {
			throw ApiException.conflict("property.roomType.hasBookings", "This room type has bookings");
		}
		if (!property.removeRoomType(roomTypeId)) {
			throw notFound();
		}
	}

	@Transactional
	public PhotoResponse addPhoto(UUID ownerId, UUID propertyId, MultipartFile file) {
		Property property = owned(ownerId, propertyId);
		if (file.isEmpty()) {
			throw ApiException.badRequest("property.photo.empty", "The file is empty");
		}
		if (file.getSize() > MAX_PHOTO_BYTES) {
			throw ApiException.badRequest("property.photo.tooLarge", "Photos can be at most 10 MB");
		}
		byte[] bytes;
		try {
			bytes = file.getBytes();
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
		ImageTypes.ImageType type = ImageTypes.detect(bytes)
			.orElseThrow(() -> ApiException.badRequest("property.photo.type", "Use a JPEG, PNG or WebP image"));
		UUID photoId = UUID.randomUUID();
		String key = property.getId() + "/" + photoId + "." + type.extension();
		PropertyPhoto photo = property.addPhoto(photoId, key, type.contentType(), bytes.length);
		try {
			storage.save(key, bytes);
		}
		catch (IOException ex) {
			throw new UncheckedIOException("Could not store photo", ex);
		}
		return PhotoResponse.from(photo);
	}

	@Transactional
	public void deletePhoto(UUID ownerId, UUID propertyId, UUID photoId) {
		PropertyPhoto photo = owned(ownerId, propertyId).removePhoto(photoId).orElseThrow(PropertyService::notFound);
		deleteQuietly(photo.getStorageKey());
	}

	@Transactional
	public PropertyResponse reorderPhotos(UUID ownerId, UUID propertyId, List<UUID> photoIds) {
		Property property = owned(ownerId, propertyId);
		property.reorderPhotos(photoIds);
		return PropertyResponse.from(property);
	}

	// Admin

	@Transactional(readOnly = true)
	public List<PropertyResponse> listByStatus(ListingStatus status) {
		return properties.findByStatusOrderBySubmittedAtAsc(status).stream().map(PropertyResponse::from).toList();
	}

	@Transactional(readOnly = true)
	public PropertyResponse getForAdmin(UUID propertyId) {
		return PropertyResponse.from(properties.findById(propertyId).orElseThrow(PropertyService::notFound));
	}

	@Transactional
	public PropertyResponse approve(UUID adminId, UUID propertyId) {
		Property property = properties.findById(propertyId).orElseThrow(PropertyService::notFound);
		property.approve(adminId);
		events.publishEvent(new ListingApproved(property.getOwnerId(), propertyId));
		return PropertyResponse.from(property);
	}

	@Transactional
	public PropertyResponse reject(UUID adminId, UUID propertyId, String reason) {
		Property property = properties.findById(propertyId).orElseThrow(PropertyService::notFound);
		property.reject(adminId, reason);
		return PropertyResponse.from(property);
	}

	// Public

	@Transactional(readOnly = true)
	public PublicPropertyResponse getPublic(UUID propertyId) {
		return PublicPropertyResponse.from(
				properties.findByIdAndStatus(propertyId, ListingStatus.APPROVED).orElseThrow(PropertyService::notFound));
	}

	/** Photo ids are random UUIDs, so a photo can be shown with a plain image link. */
	@Transactional(readOnly = true)
	public StoredPhoto openPhoto(UUID photoId) {
		PropertyPhoto photo = properties.findPhoto(photoId).orElseThrow(PropertyService::notFound);
		try {
			return new StoredPhoto(photo.getContentType(), storage.open(photo.getStorageKey()));
		}
		catch (IOException ex) {
			log.warn("Photo {} is in the database but not in storage", photoId);
			throw notFound();
		}
	}

	public record StoredPhoto(String contentType, InputStream content) {
	}

	private Property owned(UUID ownerId, UUID propertyId) {
		// Someone else's listing looks the same as a missing one.
		return properties.findByIdAndOwnerId(propertyId, ownerId).orElseThrow(PropertyService::notFound);
	}

	private void deleteQuietly(String key) {
		try {
			storage.delete(key);
		}
		catch (IOException ex) {
			log.warn("Could not delete photo file {}", key, ex);
		}
	}

	private static ApiException notFound() {
		return new ApiException(HttpStatus.NOT_FOUND, "property.notFound", "Listing not found");
	}

}
