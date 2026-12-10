package ao.kubatastay.booking;

import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;

/** Lets other features read a booking. Changes go through BookingService. */
@Component
public class BookingLookup {

	private final BookingRepository bookings;

	BookingLookup(BookingRepository bookings) {
		this.bookings = bookings;
	}

	public Optional<Booking> find(UUID bookingId) {
		return bookings.findById(bookingId);
	}

}
