package ao.kubatastay.booking;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import org.springframework.stereotype.Component;

import ao.kubatastay.availability.BookedRooms;
import ao.kubatastay.property.RoomTypeBookings;

/** Answers the calendar's and the listing editor's questions about booked rooms. */
@Component
class BookingCalendar implements BookedRooms, RoomTypeBookings {

	/** Later than any booking can end. */
	private static final LocalDate FAR_AWAY = LocalDate.of(9999, 1, 1);

	private final BookingRepository bookings;

	private final Clock clock;

	BookingCalendar(BookingRepository bookings, Clock clock) {
		this.bookings = bookings;
		this.clock = clock;
	}

	@Override
	public List<Booked> find(Collection<UUID> propertyIds, LocalDate from, LocalDate to) {
		return bookings.findOverlapping(propertyIds, BookingStatus.HOLDING_ROOMS, from, to.plusDays(1))
			.stream()
			.map(b -> new Booked(b.getPropertyId(), b.getRoomTypeId(), b.getCheckIn(), b.getCheckOut(), b.getRooms()))
			.toList();
	}

	@Override
	public boolean hasBookings(UUID roomTypeId) {
		return bookings.existsByRoomTypeId(roomTypeId);
	}

	@Override
	public int mostRoomsBooked(UUID propertyId, UUID roomTypeId) {
		return RoomAllocator.roomsNeeded(currentStays(propertyId, roomTypeId));
	}

	/** Stays that still hold rooms today or later. */
	List<RoomAllocator.Stay> currentStays(UUID propertyId, UUID roomTypeId) {
		return bookings
			.findOverlapping(List.of(propertyId), BookingStatus.HOLDING_ROOMS, LocalDate.now(clock), FAR_AWAY)
			.stream()
			.filter(b -> Objects.equals(b.getRoomTypeId(), roomTypeId))
			.map(RoomAllocator.Stay::of)
			.toList();
	}

}
