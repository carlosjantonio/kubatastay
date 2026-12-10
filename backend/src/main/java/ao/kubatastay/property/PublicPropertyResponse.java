package ao.kubatastay.property;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import ao.kubatastay.property.PropertyResponse.PhotoResponse;
import ao.kubatastay.property.PropertyResponse.RoomTypeResponse;

/**
 * A live listing as guests see it. The street address and exact location stay
 * hidden; guests get them once a booking is confirmed.
 */
public record PublicPropertyResponse(UUID id, PropertyType type, String title, String description,
		String houseRules, String province, String city, String neighbourhood, BigDecimal approxLatitude,
		BigDecimal approxLongitude, LocalTime checkInFrom, LocalTime checkOutUntil,
		CancellationPolicy cancellationPolicy, Integer maxGuests, Integer bedrooms, Integer bathrooms,
		Set<Amenity> amenities, List<RoomTypeResponse> roomTypes, List<PhotoResponse> photos, String whatsapp) {

	public static PublicPropertyResponse from(Property p) {
		return new PublicPropertyResponse(p.getId(), p.getType(), p.getTitle(), p.getDescription(),
				p.getHouseRules(), p.getProvince(), p.getCity(), p.getNeighbourhood(), approximate(p.getLatitude()),
				approximate(p.getLongitude()), p.getCheckInFrom(), p.getCheckOutUntil(), p.getCancellationPolicy(),
				p.getMaxGuests(), p.getBedrooms(), p.getBathrooms(), p.getAmenities(),
				p.getRoomTypes().stream().map(RoomTypeResponse::from).toList(),
				p.getPhotos().stream().map(PhotoResponse::from).toList(), p.getWhatsapp());
	}

	/** Two decimals is about 1 km: enough for a map pin, not enough to find the door. */
	private static BigDecimal approximate(BigDecimal coordinate) {
		return coordinate == null ? null : coordinate.setScale(2, java.math.RoundingMode.HALF_UP);
	}

}
