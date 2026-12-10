package ao.kubatastay.property;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import jakarta.persistence.CascadeType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import org.springframework.http.HttpStatus;

import ao.kubatastay.common.web.ApiException;
import ao.kubatastay.user.PhoneNumbers;

/** A listing: a hotel or guesthouse with room types, or a whole home. */
@Entity
@Table(name = "properties")
public class Property {

	/** Photos a listing needs before it can be submitted for review. */
	public static final int MIN_PHOTOS = 3;

	public static final int MAX_PHOTOS = 20;

	@Id
	private UUID id;

	@Column(name = "owner_id", nullable = false, updatable = false)
	private UUID ownerId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private PropertyType type;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private ListingStatus status;

	@Column(nullable = false)
	private String title;

	@Column(nullable = false)
	private String description;

	@Column(name = "house_rules", nullable = false)
	private String houseRules;

	@Column(nullable = false)
	private String province;

	@Column(nullable = false)
	private String city;

	private String neighbourhood;

	@Column(nullable = false)
	private String address;

	private BigDecimal latitude;

	private BigDecimal longitude;

	@Column(name = "check_in_from")
	private LocalTime checkInFrom;

	@Column(name = "check_out_until")
	private LocalTime checkOutUntil;

	@Enumerated(EnumType.STRING)
	@Column(name = "cancellation_policy", nullable = false)
	private CancellationPolicy cancellationPolicy;

	@Column(name = "max_guests")
	private Integer maxGuests;

	private Integer bedrooms;

	private Integer bathrooms;

	@ElementCollection
	@CollectionTable(name = "property_amenities", joinColumns = @JoinColumn(name = "property_id"))
	@Column(name = "amenity")
	@Enumerated(EnumType.STRING)
	private Set<Amenity> amenities = EnumSet.noneOf(Amenity.class);

	private String whatsapp;

	@OneToMany(mappedBy = "property", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("createdAt")
	private List<RoomType> roomTypes = new ArrayList<>();

	@OneToMany(mappedBy = "property", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("position")
	private List<PropertyPhoto> photos = new ArrayList<>();

	@Column(name = "rejection_reason")
	private String rejectionReason;

	@Column(name = "pause_reason")
	private String pauseReason;

	@Column(name = "paused_by")
	private UUID pausedBy;

	@Column(name = "submitted_at")
	private Instant submittedAt;

	@Column(name = "reviewed_at")
	private Instant reviewedAt;

	@Column(name = "reviewed_by")
	private UUID reviewedBy;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected Property() {
	}

	public Property(UUID ownerId, PropertyRequest request) {
		this.id = UUID.randomUUID();
		this.ownerId = ownerId;
		this.status = ListingStatus.DRAFT;
		this.createdAt = Instant.now();
		this.updatedAt = this.createdAt;
		this.type = request.type();
		update(request);
	}

	@PreUpdate
	void touch() {
		this.updatedAt = Instant.now();
	}

	/** The type is fixed once created: a hotel's room types make no sense on a home. */
	public void update(PropertyRequest request) {
		if (request.type() != type) {
			throw ApiException.badRequest("property.type.immutable", "A listing's type cannot be changed");
		}
		this.whatsapp = request.whatsapp() == null || request.whatsapp().isBlank() ? null
				: PhoneNumbers.normalize(request.whatsapp())
					.orElseThrow(() -> ApiException.badRequest("property.whatsapp.invalid", "WhatsApp number is not valid"));
		this.title = request.title().trim();
		this.description = trimOrEmpty(request.description());
		this.houseRules = trimOrEmpty(request.houseRules());
		this.province = request.province().trim();
		this.city = request.city().trim();
		this.neighbourhood = request.neighbourhood() == null || request.neighbourhood().isBlank() ? null
				: request.neighbourhood().trim();
		this.address = trimOrEmpty(request.address());
		this.latitude = request.latitude();
		this.longitude = request.longitude();
		this.checkInFrom = request.checkInFrom();
		this.checkOutUntil = request.checkOutUntil();
		this.cancellationPolicy = request.cancellationPolicy() == null ? CancellationPolicy.MODERATE
				: request.cancellationPolicy();
		this.amenities.clear();
		if (request.amenities() != null) {
			this.amenities.addAll(request.amenities());
		}
		if (type.sellsRooms()) {
			this.maxGuests = null;
			this.bedrooms = null;
			this.bathrooms = null;
		}
		else {
			this.maxGuests = request.maxGuests();
			this.bedrooms = request.bedrooms();
			this.bathrooms = request.bathrooms();
		}
	}

	/** What the listing still lacks before it can be submitted; empty when it is ready. */
	public List<String> missingForReview() {
		List<String> missing = new ArrayList<>();
		if (description.length() < 30) {
			missing.add("description");
		}
		if (address.isBlank()) {
			missing.add("address");
		}
		if (photos.size() < MIN_PHOTOS) {
			missing.add("photos");
		}
		if (type.sellsRooms() && roomTypes.isEmpty()) {
			missing.add("roomTypes");
		}
		if (!type.sellsRooms() && maxGuests == null) {
			missing.add("maxGuests");
		}
		return missing;
	}

	public void submitForReview() {
		if (status != ListingStatus.DRAFT && status != ListingStatus.REJECTED) {
			throw ApiException.conflict("property.status.notSubmittable", "Only drafts and rejected listings can be submitted");
		}
		List<String> missing = missingForReview();
		if (!missing.isEmpty()) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "property.incomplete",
					"Listing is missing: " + String.join(", ", missing))
				.with("missing", missing);
		}
		this.status = ListingStatus.PENDING_REVIEW;
		this.submittedAt = Instant.now();
		this.rejectionReason = null;
	}

	public void approve(UUID adminId) {
		requirePendingReview();
		this.status = ListingStatus.APPROVED;
		this.reviewedAt = Instant.now();
		this.reviewedBy = adminId;
	}

	public void reject(UUID adminId, String reason) {
		requirePendingReview();
		this.status = ListingStatus.REJECTED;
		this.rejectionReason = reason.trim();
		this.reviewedAt = Instant.now();
		this.reviewedBy = adminId;
	}

	/** Hidden, without new bookings, until an admin resumes it. Existing bookings stay. */
	public void pause(UUID adminId, String reason) {
		if (status != ListingStatus.APPROVED) {
			throw ApiException.conflict("property.status.notLive", "Only live listings can be paused");
		}
		this.status = ListingStatus.PAUSED;
		this.pauseReason = reason.trim();
		this.pausedBy = adminId;
	}

	public void resume() {
		if (status != ListingStatus.PAUSED) {
			throw ApiException.conflict("property.status.notPaused", "The listing is not paused");
		}
		this.status = ListingStatus.APPROVED;
		this.pauseReason = null;
	}

	private void requirePendingReview() {
		if (status != ListingStatus.PENDING_REVIEW) {
			throw ApiException.conflict("property.status.notPending", "Listing is not waiting for review");
		}
	}

	public boolean isDeletable() {
		return status == ListingStatus.DRAFT || status == ListingStatus.REJECTED;
	}

	public RoomType addRoomType(RoomTypeRequest request) {
		if (!type.sellsRooms()) {
			throw ApiException.badRequest("property.roomTypes.notAllowed", "Whole homes have no room types");
		}
		RoomType roomType = new RoomType(this, request);
		roomTypes.add(roomType);
		return roomType;
	}

	public Optional<RoomType> findRoomType(UUID roomTypeId) {
		return roomTypes.stream().filter(r -> r.getId().equals(roomTypeId)).findFirst();
	}

	public boolean removeRoomType(UUID roomTypeId) {
		return roomTypes.removeIf(r -> r.getId().equals(roomTypeId));
	}

	public PropertyPhoto addPhoto(UUID photoId, String storageKey, String contentType, long sizeBytes) {
		if (photos.size() >= MAX_PHOTOS) {
			throw ApiException.badRequest("property.photos.tooMany", "A listing can have at most " + MAX_PHOTOS + " photos");
		}
		int position = photos.stream().mapToInt(PropertyPhoto::getPosition).max().orElse(-1) + 1;
		PropertyPhoto photo = new PropertyPhoto(photoId, this, storageKey, contentType, sizeBytes, position);
		photos.add(photo);
		return photo;
	}

	public Optional<PropertyPhoto> removePhoto(UUID photoId) {
		Optional<PropertyPhoto> photo = photos.stream().filter(p -> p.getId().equals(photoId)).findFirst();
		photo.ifPresent(photos::remove);
		return photo;
	}

	/** Puts photos in the given order; the first is the cover photo. */
	public void reorderPhotos(List<UUID> photoIds) {
		if (photoIds.size() != photos.size() || !photoIds.containsAll(photos.stream().map(PropertyPhoto::getId).toList())) {
			throw ApiException.badRequest("property.photos.orderMismatch", "Send every photo id exactly once");
		}
		for (PropertyPhoto photo : photos) {
			photo.setPosition(photoIds.indexOf(photo.getId()));
		}
		photos.sort(Comparator.comparingInt(PropertyPhoto::getPosition));
	}

	private static String trimOrEmpty(String value) {
		return value == null ? "" : value.trim();
	}

	public String getPauseReason() {
		return pauseReason;
	}

	public UUID getId() {
		return id;
	}

	public UUID getOwnerId() {
		return ownerId;
	}

	public PropertyType getType() {
		return type;
	}

	public ListingStatus getStatus() {
		return status;
	}

	public String getTitle() {
		return title;
	}

	public String getDescription() {
		return description;
	}

	public String getHouseRules() {
		return houseRules;
	}

	public String getProvince() {
		return province;
	}

	public String getCity() {
		return city;
	}

	public String getNeighbourhood() {
		return neighbourhood;
	}

	public String getAddress() {
		return address;
	}

	public BigDecimal getLatitude() {
		return latitude;
	}

	public BigDecimal getLongitude() {
		return longitude;
	}

	public LocalTime getCheckInFrom() {
		return checkInFrom;
	}

	public LocalTime getCheckOutUntil() {
		return checkOutUntil;
	}

	public CancellationPolicy getCancellationPolicy() {
		return cancellationPolicy;
	}

	public Integer getMaxGuests() {
		return maxGuests;
	}

	public Integer getBedrooms() {
		return bedrooms;
	}

	public Integer getBathrooms() {
		return bathrooms;
	}

	/** With country code. Public, unlike the owner's phone; null when the owner does not want WhatsApp. */
	public String getWhatsapp() {
		return whatsapp;
	}

	public Set<Amenity> getAmenities() {
		return amenities.isEmpty() ? Set.of() : EnumSet.copyOf(amenities);
	}

	public List<RoomType> getRoomTypes() {
		return List.copyOf(roomTypes);
	}

	public List<PropertyPhoto> getPhotos() {
		return List.copyOf(photos);
	}

	public String getRejectionReason() {
		return rejectionReason;
	}

	public Instant getSubmittedAt() {
		return submittedAt;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

}
