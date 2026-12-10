package ao.kubatastay.messaging;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import ao.kubatastay.booking.BookingStatus;

/** A conversation as one of its two people sees it. The last message is null when nobody has written yet. */
public record ConversationResponse(UUID id, UUID propertyId, String propertyTitle, String photoUrl, Side mySide,
		String otherName, String lastMessage, Instant lastMessageAt, int unread) {

	public enum Side {

		GUEST, HOST

	}

	/** With this guest's bookings of the listing, newest first. */
	public record Details(ConversationResponse conversation, List<BookingSummary> bookings) {
	}

	public record BookingSummary(UUID id, BookingStatus status, LocalDate checkIn, LocalDate checkOut) {
	}

	public record Message(long id, boolean mine, String text, Instant sentAt) {
	}

}
