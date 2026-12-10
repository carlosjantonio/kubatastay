package ao.kubatastay.property;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** A listing as its owner or an admin sees it, including review status. */
public record PropertyResponse(UUID id, UUID ownerId, PropertyType type, ListingStatus status, String title,
		String description, String houseRules, String province, String city, String neighbourhood, String address,
		BigDecimal latitude, BigDecimal longitude, LocalTime checkInFrom, LocalTime checkOutUntil,
		CancellationPolicy cancellationPolicy, Integer maxGuests, Integer bedrooms, Integer bathrooms,
		Set<Amenity> amenities, List<RoomTypeResponse> roomTypes, List<PhotoResponse> photos,
		List<String> missingForReview, String rejectionReason, Instant submittedAt, Instant createdAt,
		String whatsapp, String pauseReason) {

	public static PropertyResponse from(Property p) {
		return new PropertyResponse(p.getId(), p.getOwnerId(), p.getType(), p.getStatus(), p.getTitle(),
				p.getDescription(), p.getHouseRules(), p.getProvince(), p.getCity(), p.getNeighbourhood(),
				p.getAddress(), p.getLatitude(), p.getLongitude(), p.getCheckInFrom(), p.getCheckOutUntil(),
				p.getCancellationPolicy(), p.getMaxGuests(), p.getBedrooms(), p.getBathrooms(), p.getAmenities(),
				p.getRoomTypes().stream().map(RoomTypeResponse::from).toList(),
				p.getPhotos().stream().map(PhotoResponse::from).toList(), p.missingForReview(), p.getRejectionReason(),
				p.getSubmittedAt(), p.getCreatedAt(), p.getWhatsapp(), p.getPauseReason());
	}

	public record RoomTypeResponse(UUID id, String name, String description, int capacity, String beds,
			int unitCount) {

		public static RoomTypeResponse from(RoomType r) {
			return new RoomTypeResponse(r.getId(), r.getName(), r.getDescription(), r.getCapacity(), r.getBeds(),
					r.getUnitCount());
		}

	}

	public record PhotoResponse(UUID id, String url, int position) {

		public static PhotoResponse from(PropertyPhoto photo) {
			return new PhotoResponse(photo.getId(), "/api/v1/public/photos/" + photo.getId(), photo.getPosition());
		}

	}

}
