package ao.kubatastay.review;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** What the review endpoints answer with. */
public final class Reviews {

	private Reviews() {
	}

	/** average has one decimal, and is null without reviews. */
	public record Rating(BigDecimal average, int count) {
	}

	/** authorName is a first name only. reply is the host's, on reviews by guests. */
	public record Review(UUID id, int rating, String text, Instant writtenAt, String authorName, String reply) {
	}

	/** A listing's or a guest's published reviews, newest first. removed counts those an admin took down. */
	public record Page(Rating rating, int removed, int page, int size, List<Review> reviews) {
	}

	/**
	 * A finished stay for one of its two people. theirs stays null until it is
	 * published; published says whether the other side can read mine,
	 * removed that an admin took mine down.
	 */
	public record OfBooking(UUID bookingId, Instant reviewUntil, boolean canReview, boolean published, boolean removed, Review mine,
			Review theirs) {
	}

	/** How other hosts rated the guest of a booking. */
	public record GuestRating(UUID bookingId, BigDecimal average, int count) {
	}

	public record ForHost(List<OfBooking> bookings, List<GuestRating> guests) {
	}

}
