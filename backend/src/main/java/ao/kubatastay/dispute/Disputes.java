package ao.kubatastay.dispute;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import ao.kubatastay.booking.BookingStatus;
import ao.kubatastay.property.ListingStatus;

/** What the dispute endpoints take and answer with. */
public final class Disputes {

	private Disputes() {
	}

	public enum Category {

		NO_ACCESS, NOT_AS_DESCRIBED, NOT_CLEAN, UNSAFE, OTHER

	}

	public record ReportRequest(@NotNull Category category, @NotBlank @Size(max = 2000) String description) {
	}

	public record ResolveRequest(@NotBlank @Size(max = 2000) String resolution) {
	}

	/** resolution and resolvedAt are null while it is open. */
	public record Report(Category category, String description, Instant openedAt, String resolution, Instant resolvedAt) {
	}

	/** For the guest of a booking. report is null when nothing was reported. */
	public record ForGuest(boolean canReport, Report report) {
	}

	/** For an admin, with both sides' contacts. */
	public record ForAdmin(UUID id, Category category, String description, Instant openedAt, String resolution,
			Instant resolvedAt, UUID bookingId, BookingStatus bookingStatus, LocalDate checkIn, LocalDate checkOut,
			long total, UUID propertyId, String propertyTitle, ListingStatus propertyStatus, UUID guestId,
			String guestName, String guestPhone, String guestEmail, UUID hostId, String hostName, String hostPhone,
			String hostEmail) {
	}

}
