package ao.kubatastay.review;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ao.kubatastay.booking.Booking.Party;
import ao.kubatastay.common.web.ApiException;
import ao.kubatastay.property.ListingStatus;
import ao.kubatastay.property.PropertyRepository;
import ao.kubatastay.review.ReviewRepository.Row;
import ao.kubatastay.review.Reviews.ForHost;
import ao.kubatastay.review.Reviews.OfBooking;
import ao.kubatastay.review.Reviews.Page;
import ao.kubatastay.review.Reviews.Review;

/**
 * After a stay both sides have 14 days to review each other. Neither sees the
 * other's review before both have written or the time is up, so nobody can
 * answer a bad review with another. Reviews cannot be changed afterwards.
 */
@Service
public class ReviewService {

	/** The view visible_reviews uses the same number of days. */
	static final Duration WINDOW = Duration.ofDays(14);

	static final int PAGE_SIZE = 10;

	private final ReviewRepository reviews;

	private final PropertyRepository properties;

	private final Clock clock;

	ReviewService(ReviewRepository reviews, PropertyRepository properties, Clock clock) {
		this.reviews = reviews;
		this.properties = properties;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public Page ofProperty(UUID propertyId, int page) {
		if (properties.findByIdAndStatus(propertyId, ListingStatus.APPROVED).isEmpty()) {
			throw new ApiException(HttpStatus.NOT_FOUND, "property.notFound", "Listing not found");
		}
		return new Page(reviews.ratingOfProperty(propertyId), reviews.countRemovedOfProperty(propertyId), page, PAGE_SIZE,
				reviews.findOfProperty(propertyId, page, PAGE_SIZE));
	}

	/** What other hosts wrote about the guest of one of this owner's bookings. */
	@Transactional(readOnly = true)
	public Page ofGuest(UUID hostId, UUID bookingId, int page) {
		UUID guestId = reviews.findGuest(hostId, bookingId).orElseThrow(ReviewService::bookingNotFound);
		return new Page(reviews.ratingOfGuest(guestId), reviews.countRemovedOfGuest(guestId), page, PAGE_SIZE,
				reviews.findOfGuest(guestId, page, PAGE_SIZE));
	}

	@Transactional(readOnly = true)
	public List<OfBooking> forGuest(UUID guestId) {
		return byBooking(reviews.findFinished(Party.GUEST, guestId), Party.GUEST);
	}

	@Transactional(readOnly = true)
	public ForHost forHost(UUID hostId) {
		return new ForHost(byBooking(reviews.findFinished(Party.HOST, hostId), Party.HOST),
				reviews.findGuestRatings(hostId));
	}

	@Transactional
	public OfBooking write(Party side, UUID me, UUID bookingId, ReviewRequest request) {
		OfBooking stay = ofBooking(side, me, bookingId);
		if (stay.mine() != null) {
			throw alreadyWritten();
		}
		if (!stay.canReview()) {
			throw ApiException.conflict("review.tooLate", "Reviews are open for 14 days after the stay");
		}
		if (!reviews.add(bookingId, side, request.rating(), request.text().strip())) {
			throw alreadyWritten();
		}
		return ofBooking(side, me, bookingId);
	}

	@Transactional
	public void reply(UUID hostId, UUID reviewId, String text) {
		boolean replied = reviews.hasReply(hostId, reviewId)
			.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "review.notFound", "Review not found"));
		if (replied || !reviews.reply(reviewId, text.strip())) {
			throw ApiException.conflict("review.reply.exists", "This review already has a reply");
		}
	}

	/** For reviews that break the rules; what is left is a note that one was removed. */
	@Transactional
	public void hide(UUID adminId, UUID reviewId) {
		if (!reviews.hide(reviewId, adminId)) {
			throw new ApiException(HttpStatus.NOT_FOUND, "review.notFound", "Review not found");
		}
	}

	private OfBooking ofBooking(Party side, UUID me, UUID bookingId) {
		return byBooking(reviews.findFinished(side, me, bookingId), side).stream()
			.findFirst()
			.orElseThrow(ReviewService::bookingNotFound);
	}

	private List<OfBooking> byBooking(List<Row> rows, Party side) {
		Instant now = clock.instant();
		return rows.stream()
			.collect(Collectors.groupingBy(Row::bookingId, LinkedHashMap::new, Collectors.toList()))
			.values()
			.stream()
			.map(stay -> {
				Row mine = stay.stream().filter(r -> r.author() == side).findFirst().orElse(null);
				Row theirs = stay.stream()
					.filter(r -> r.author() != null && r.author() != side && r.visible())
					.findFirst()
					.orElse(null);
				Instant until = stay.getFirst().completedAt().plus(WINDOW);
				return new OfBooking(stay.getFirst().bookingId(), until, mine == null && now.isBefore(until),
						mine != null && mine.visible(), mine != null && mine.removed(), review(mine), review(theirs));
			})
			.toList();
	}

	private static Review review(Row r) {
		return r == null ? null
				: new Review(r.id(), r.rating(), r.text(), r.writtenAt(), r.authorName(), r.reply());
	}

	private static ApiException alreadyWritten() {
		return ApiException.conflict("review.exists", "You have already reviewed this stay");
	}

	private static ApiException bookingNotFound() {
		return new ApiException(HttpStatus.NOT_FOUND, "booking.notFound", "Booking not found");
	}

}
