package ao.kubatastay.admin;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import ao.kubatastay.booking.Booking.Party;
import ao.kubatastay.booking.BookingSource;
import ao.kubatastay.booking.BookingStatus;

/** What admins see across all owners. */
public final class AdminViews {

	private AdminViews() {
	}

	/** Everything waiting for an admin. */
	public record Overview(int pendingListings, int pendingVerifications, int openDisputes) {
	}

	/** total counts all pages. */
	public record Page<T>(int total, int page, int size, List<T> items) {
	}

	/** verification is null when the owner sent nothing, trialEndsOn before the first live listing. */
	public record OwnerRow(UUID id, String name, String email, String phone, Instant joinedAt, String verification,
			LocalDate trialEndsOn, int liveListings, int confirmedThisMonth) {
	}

	/** Any booking with both sides' contacts, whatever its status. */
	public record BookingRow(UUID id, BookingStatus status, BookingSource source, UUID propertyId, String propertyTitle,
			String city, LocalDate checkIn, LocalDate checkOut, int rooms, int guests, long total, String reason,
			Party cancelledBy, Instant createdAt, String guestName, String guestPhone, String guestEmail, String hostName,
			String hostPhone, String hostEmail, boolean disputed) {
	}

}
