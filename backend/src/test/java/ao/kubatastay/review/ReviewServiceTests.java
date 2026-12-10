package ao.kubatastay.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

import ao.kubatastay.booking.Booking.Party;
import ao.kubatastay.common.web.ApiException;
import ao.kubatastay.property.PropertyRepository;
import ao.kubatastay.review.ReviewRepository.Row;
import ao.kubatastay.review.Reviews.OfBooking;

/** The 14 days, one review each and one reply, with mocked repositories; no database. */
class ReviewServiceTests {

	static final Instant NOW = Instant.parse("2027-01-20T09:00:00Z");

	final ReviewRepository reviews = mock();

	final PropertyRepository properties = mock();

	final ReviewService service = new ReviewService(reviews, properties, Clock.fixed(NOW, ZoneOffset.UTC));

	final UUID me = UUID.randomUUID();

	final UUID booking = UUID.randomUUID();

	final ReviewRequest five = new ReviewRequest(5, "  Muito limpo.\n");

	private Row row(Duration ago, Party author, boolean visible) {
		return author == null ? new Row(booking, NOW.minus(ago), null, false, false, null, null, null, null, null, null)
				: new Row(booking, NOW.minus(ago), author, visible, false, UUID.randomUUID(), 4, "Texto", NOW, "Ana", null);
	}

	private void stay(Party side, Row... rows) {
		when(reviews.findFinished(side, me, booking)).thenReturn(List.of(rows));
		when(reviews.findFinished(side, me)).thenReturn(List.of(rows));
	}

	private static void refused(String code, ThrowingCallable step) {
		assertThatThrownBy(step).isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo(code));
	}

	@Test
	void reviewsAreOpenUntilTheFourteenDaysAreOver() {
		when(reviews.add(any(), any(), anyInt(), any())).thenReturn(true);
		stay(Party.GUEST, row(Duration.ofDays(14).minusSeconds(1), null, false));
		service.write(Party.GUEST, me, booking, five);
		verify(reviews).add(booking, Party.GUEST, 5, "Muito limpo.");

		stay(Party.HOST, row(Duration.ofDays(14), null, false));
		refused("review.tooLate", () -> service.write(Party.HOST, me, booking, five));
	}

	@Test
	void oneReviewEach() {
		stay(Party.GUEST, row(Duration.ofDays(1), Party.GUEST, false));
		refused("review.exists", () -> service.write(Party.GUEST, me, booking, five));
		// Two clicks at once: the second insert does nothing
		stay(Party.GUEST, row(Duration.ofDays(1), null, false));
		when(reviews.add(any(), any(), anyInt(), any())).thenReturn(false);
		refused("review.exists", () -> service.write(Party.GUEST, me, booking, five));
	}

	@Test
	void othersStaysAreNotFound() {
		refused("booking.notFound", () -> service.write(Party.GUEST, me, booking, five));
		refused("booking.notFound", () -> service.ofGuest(me, booking, 0));
		refused("property.notFound", () -> service.ofProperty(UUID.randomUUID(), 0));
		verify(reviews, never()).add(any(), any(), anyInt(), any());
	}

	@Test
	void aHiddenReviewIsNotShownAndDoesNotSayItExists() {
		stay(Party.GUEST, row(Duration.ofDays(2), Party.HOST, false));
		OfBooking waiting = service.forGuest(me).getFirst();
		assertThat(waiting.theirs()).isNull();
		assertThat(waiting.mine()).isNull();
		assertThat(waiting.canReview()).isTrue();
		assertThat(waiting.reviewUntil()).isEqualTo(NOW.plus(Duration.ofDays(12)));

		stay(Party.GUEST, row(Duration.ofDays(2), Party.HOST, true), row(Duration.ofDays(2), Party.GUEST, true));
		OfBooking both = service.forGuest(me).getFirst();
		assertThat(both.theirs()).isNotNull();
		assertThat(both.published()).isTrue();
		assertThat(both.canReview()).isFalse();
	}

	@Test
	void oneReplyToAPublishedReview() {
		UUID review = UUID.randomUUID();
		when(reviews.hasReply(me, review)).thenReturn(Optional.empty());
		refused("review.notFound", () -> service.reply(me, review, "Obrigada"));
		when(reviews.hasReply(me, review)).thenReturn(Optional.of(true));
		refused("review.reply.exists", () -> service.reply(me, review, "Obrigada"));
		when(reviews.hasReply(me, review)).thenReturn(Optional.of(false));
		when(reviews.reply(review, "Obrigada")).thenReturn(true);
		service.reply(me, review, " Obrigada ");
		verify(reviews).reply(review, "Obrigada");
	}

}
