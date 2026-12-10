package ao.kubatastay.booking;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

import ao.kubatastay.property.CancellationPolicy;
import ao.kubatastay.property.Property;
import ao.kubatastay.property.PropertyType;
import ao.kubatastay.property.RoomType;
import ao.kubatastay.user.User;

/**
 * A booking for its guest or its owner. The address and the other side's phone
 * are null until the booking is confirmed.
 */
public record BookingResponse(UUID id, BookingStatus status, BookingSource source, Place property, UUID roomTypeId,
		String roomName, LocalDate checkIn, LocalDate checkOut, int rooms, int guests, long total, String currency,
		CancellationPolicy cancellationPolicy, String message, String reason, Booking.Party cancelledBy,
		Instant expiresAt, Instant createdAt, String guestName, String guestPhone, String guestEmail, String hostName,
		String hostPhone) {

	public record Place(UUID id, PropertyType type, String title, String neighbourhood, String city, String province,
			LocalTime checkInFrom, LocalTime checkOutUntil, String address, BigDecimal latitude, BigDecimal longitude) {
	}

	static BookingResponse from(Booking b, Property p, User host) {
		boolean shared = b.isContactShared();
		return new BookingResponse(b.getId(), b.getStatus(), b.getSource(),
				new Place(p.getId(), p.getType(), p.getTitle(), p.getNeighbourhood(), p.getCity(), p.getProvince(),
						p.getCheckInFrom(), p.getCheckOutUntil(), shared ? p.getAddress() : null,
						shared ? p.getLatitude() : null, shared ? p.getLongitude() : null),
				b.getRoomTypeId(), p.findRoomType(b.getRoomTypeId()).map(RoomType::getName).orElse(null), b.getCheckIn(),
				b.getCheckOut(), b.getRooms(), b.getGuests(), b.getTotal(), "AOA", b.getCancellationPolicy(), b.getMessage(),
				b.getReason(), b.getCancelledBy(), b.getExpiresAt(), b.getCreatedAt(), b.getGuestName(),
				shared ? b.getGuestPhone() : null, shared ? b.getGuestEmail() : null, host.getFullName(),
				shared ? host.getPhone() : null);
	}

}
