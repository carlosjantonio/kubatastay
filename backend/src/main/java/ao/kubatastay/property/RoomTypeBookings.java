package ao.kubatastay.property;

import java.util.UUID;

/** Protects room types that have bookings. Implemented by the booking package. */
public interface RoomTypeBookings {

	boolean hasBookings(UUID roomTypeId);

	/** The most rooms of this type that are booked on any night from today on. */
	int mostRoomsBooked(UUID propertyId, UUID roomTypeId);

}
