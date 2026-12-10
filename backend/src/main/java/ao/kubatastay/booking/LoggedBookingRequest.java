package ao.kubatastay.booking;

import java.time.LocalDate;
import java.util.UUID;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** A booking the owner agreed on WhatsApp or by phone. Without a total, the calendar's price is used. */
public record LoggedBookingRequest(
		UUID roomTypeId,
		@NotNull LocalDate checkIn,
		@NotNull LocalDate checkOut,
		@NotNull @Min(1) @Max(100) Integer rooms,
		@NotNull @Min(1) @Max(1000) Integer guests,
		@NotNull BookingSource source,
		@NotBlank @Size(max = 120) String guestName,
		@Size(max = 30) String guestPhone,
		@Email @Size(max = 254) String guestEmail,
		@Min(0) @Max(100_000_000_000L) Long total,
		@Size(max = 1000) String note) {

	@AssertTrue(message = "APP bookings are made by guests")
	boolean isSourceAllowed() {
		return source != BookingSource.APP;
	}

}
