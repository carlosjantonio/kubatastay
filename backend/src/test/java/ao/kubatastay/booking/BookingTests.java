package ao.kubatastay.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

import ao.kubatastay.booking.Booking.Party;
import ao.kubatastay.common.web.ApiException;
import ao.kubatastay.property.Fixtures;
import ao.kubatastay.property.Property;
import ao.kubatastay.user.Role;
import ao.kubatastay.user.User;

/** Which steps are allowed from which state. Plain logic, no database. */
class BookingTests {

	static final Instant NOW = Instant.parse("2027-01-04T09:00:00Z");

	static final LocalDate ARRIVAL = LocalDate.of(2027, 1, 7);

	final Booking booking = requested();

	private static Booking requested() {
		Property hotel = Fixtures.readyHotel(UUID.randomUUID());
		User guest = new User("Rui Neto", "rui@example.ao", "+244923000001", "x", Set.of(Role.GUEST));
		var request = new BookingRequest(hotel.getId(), hotel.getRoomTypes().getFirst().getId(), ARRIVAL,
				ARRIVAL.plusDays(2), 1, 2, 80_000L, "  Chegamos tarde ");
		return Booking.requested(hotel, guest, request, 80_000, NOW, NOW.plus(Duration.ofHours(24)));
	}

	private static void refused(String code, ThrowingCallable step) {
		assertThatThrownBy(step).isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo(code));
	}

	@Test
	void fullStay() {
		assertThat(booking.getMessage()).isEqualTo("Chegamos tarde");
		assertThat(booking.isContactShared()).isFalse();
		booking.confirm(NOW);
		assertThat(booking.isContactShared()).isTrue();
		refused("booking.tooEarly", () -> booking.checkIn(ARRIVAL.minusDays(1)));
		booking.checkIn(ARRIVAL);
		refused("booking.status.changed", () -> booking.cancel(Party.GUEST, null));
		booking.complete(NOW);
		assertThat(booking.getStatus()).isEqualTo(BookingStatus.COMPLETED);
	}

	@Test
	void aRequestCanBeAnsweredOnceAndOnlyInTime() {
		refused("booking.expired", () -> booking.confirm(NOW.plus(Duration.ofHours(24))));
		booking.decline(" ", NOW);
		assertThat(booking.getReason()).isNull();
		refused("booking.status.changed", () -> booking.confirm(NOW));

		Booking lapsed = requested();
		lapsed.expire();
		refused("booking.expired", () -> lapsed.confirm(NOW));
	}

	@Test
	void guestsWithdrawRequestsButOwnersDeclineThem() {
		refused("booking.status.changed", () -> booking.cancel(Party.HOST, null));
		booking.cancel(Party.GUEST, "Mudança de planos");
		assertThat(booking.getStatus()).isEqualTo(BookingStatus.CANCELLED);
		assertThat(booking.getCancelledBy()).isEqualTo(Party.GUEST);
		assertThat(booking.isContactShared()).isFalse();
	}

	@Test
	void noShowOnlyAfterConfirmationAndFromTheArrivalDay() {
		refused("booking.status.changed", () -> booking.noShow(ARRIVAL));
		booking.confirm(NOW);
		refused("booking.tooEarly", () -> booking.noShow(ARRIVAL.minusDays(1)));
		booking.noShow(ARRIVAL);
		refused("booking.status.changed", () -> booking.checkIn(ARRIVAL));
	}

}
