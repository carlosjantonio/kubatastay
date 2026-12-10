package ao.kubatastay.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import ao.kubatastay.availability.CalendarService;
import ao.kubatastay.availability.QuoteResponse;
import ao.kubatastay.booking.BookingEvent.Type;
import ao.kubatastay.common.web.ApiException;
import ao.kubatastay.property.Fixtures;
import ao.kubatastay.property.Property;
import ao.kubatastay.property.PropertyRepository;
import ao.kubatastay.user.Role;
import ao.kubatastay.user.User;
import ao.kubatastay.user.UserRepository;

/** Booking rules with everything around them mocked; no database. */
class BookingServiceTests {

	static final Instant NOW = Instant.parse("2027-01-04T09:00:00Z");

	static final LocalDate MONDAY = LocalDate.of(2027, 1, 4);

	final BookingRepository bookings = mock();

	final BookedRoomRepository bookedRooms = mock();

	final BookingCalendar bookingCalendar = mock();

	final PropertyRepository properties = mock();

	final UserRepository users = mock();

	final CalendarService calendar = mock();

	final ApplicationEventPublisher events = mock();

	final BookingService service = new BookingService(bookings, bookedRooms, bookingCalendar, properties, users, calendar,
			events, Clock.fixed(NOW, ZoneId.of("Africa/Luanda")), 24);

	final User host = new User("Ana Silva", "ana@example.ao", "+244923000002", "x", Set.of(Role.HOST));

	final User guest = new User("Rui Neto", "rui@example.ao", "+244923000001", "x", Set.of(Role.GUEST));

	/** One room type with four rooms. */
	final Property hotel = Fixtures.readyHotel(host.getId());

	final UUID room = hotel.getRoomTypes().getFirst().getId();

	@BeforeEach
	void setUp() {
		guest.markPhoneVerified();
		for (User user : List.of(host, guest)) {
			when(users.findById(user.getId())).thenReturn(Optional.of(user));
		}
		when(properties.findById(hotel.getId())).thenReturn(Optional.of(hotel));
		when(properties.findAndLock(hotel.getId())).thenReturn(Optional.of(hotel));
		when(properties.findByIdAndOwnerId(hotel.getId(), host.getId())).thenReturn(Optional.of(hotel));
		when(bookings.save(any())).thenAnswer(inv -> inv.getArgument(0));
		quote(null, 80_000L);
	}

	private void quote(QuoteResponse.Reason reason, Long total) {
		QuoteResponse quote = mock();
		when(quote.available()).thenReturn(reason == null);
		when(quote.reason()).thenReturn(reason);
		when(quote.total()).thenReturn(total);
		when(calendar.quote(eq(hotel.getId()), any(), any(), any(), anyInt(), anyInt())).thenReturn(quote);
	}

	private BookingRequest request(LocalDate checkIn, long expectedTotal) {
		return new BookingRequest(hotel.getId(), room, checkIn, checkIn.plusDays(2), 1, 2, expectedTotal, "Olá");
	}

	private Booking existing(int rooms) {
		var request = new BookingRequest(hotel.getId(), room, MONDAY.plusDays(3), MONDAY.plusDays(5), rooms, 2, 80_000L, null);
		Booking b = Booking.requested(hotel, guest, request, 80_000, NOW, NOW.plus(Duration.ofHours(24)));
		when(bookings.findAndLock(b.getId())).thenReturn(Optional.of(b));
		return b;
	}

	private static void refused(String code, ThrowingCallable step) {
		assertThatThrownBy(step).isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo(code));
	}

	@Test
	void aRequestWaits24HoursAndHoldsNoRooms() {
		BookingResponse response = service.request(guest.getId(), request(MONDAY.plusDays(3), 80_000));
		assertThat(response.status()).isEqualTo(BookingStatus.REQUESTED);
		assertThat(response.expiresAt()).isEqualTo(NOW.plus(Duration.ofHours(24)));
		assertThat(response.property().address()).isNull();
		assertThat(response.hostPhone()).isNull();
		assertThat(response.guestPhone()).isNull();
		verify(events).publishEvent(new BookingEvent(response.id(), Type.REQUESTED));
		verifyNoInteractions(bookedRooms);
	}

	@Test
	void aRequestForTodayLapsesWhenTheDayEnds() {
		// Midnight in Luanda is 23:00 UTC
		assertThat(service.request(guest.getId(), request(MONDAY, 80_000)).expiresAt())
			.isEqualTo(Instant.parse("2027-01-04T23:00:00Z"));
	}

	@Test
	void refusedRequestsSaveNothing() {
		refused("booking.priceChanged", () -> service.request(guest.getId(), request(MONDAY, 79_000)));

		when(bookings.guestHasBooking(any(), any(), any(), any(), any())).thenReturn(true);
		refused("booking.duplicate", () -> service.request(guest.getId(), request(MONDAY, 80_000)));

		quote(QuoteResponse.Reason.NOT_AVAILABLE, null);
		refused("booking.unavailable", () -> service.request(guest.getId(), request(MONDAY, 80_000)));

		refused("booking.phone.unverified", () -> service.request(host.getId(), request(MONDAY, 80_000)));
		host.markPhoneVerified();
		refused("booking.ownListing", () -> service.request(host.getId(), request(MONDAY, 80_000)));

		verify(bookings, never()).save(any());
		verifyNoInteractions(events);
	}

	@Test
	void confirmingHoldsRoomsAndSharesContacts() {
		Booking b = existing(2);
		BookingResponse response = service.confirm(host.getId(), b.getId());
		assertThat(response.status()).isEqualTo(BookingStatus.CONFIRMED);
		assertThat(response.property().address()).isEqualTo("Rua Major Kanhangulo 10");
		assertThat(response.guestPhone()).isEqualTo("+244923000001");
		verify(bookedRooms).replace(eq(room), any(), any());
		verify(events).publishEvent(new BookingEvent(b.getId(), Type.CONFIRMED));
	}

	@Test
	void confirmingFailsWhenTooFewRoomsAreLeft() {
		Booking b = existing(2);
		when(bookingCalendar.currentStays(hotel.getId(), room))
			.thenReturn(List.of(new RoomAllocator.Stay(UUID.randomUUID(), MONDAY, MONDAY.plusDays(4), 3)));
		refused("booking.noRooms", () -> service.confirm(host.getId(), b.getId()));
		verifyNoInteractions(bookedRooms, events);
	}

	@Test
	void otherPeoplesBookingsLookMissing() {
		Booking b = existing(1);
		refused("booking.notFound", () -> service.confirm(guest.getId(), b.getId()));
		refused("booking.notFound", () -> service.cancelAsGuest(host.getId(), b.getId(), null));
		when(bookings.findById(b.getId())).thenReturn(Optional.of(b));
		refused("booking.notFound", () -> service.getForGuest(host.getId(), b.getId()));
	}

	@Test
	void cancellingFreesTheRooms() {
		Booking b = existing(1);
		service.confirm(host.getId(), b.getId());
		service.cancelAsGuest(guest.getId(), b.getId(), "Mudei de planos");
		verify(bookedRooms).release(b.getId());
		verify(events).publishEvent(new BookingEvent(b.getId(), Type.CANCELLED_BY_GUEST));
	}

	@Test
	void ownersCanWriteDownBookingsEvenOnClosedNights() {
		quote(QuoteResponse.Reason.NOT_AVAILABLE, null);
		var noTotal = new LoggedBookingRequest(room, MONDAY, MONDAY.plusDays(1), 1, 2, BookingSource.WHATSAPP, " Zé ",
				"923 111 222", "", null, null);
		refused("booking.total.required", () -> service.log(host.getId(), hotel.getId(), noTotal));
		var logged = new LoggedBookingRequest(room, MONDAY, MONDAY.plusDays(1), 1, 2, BookingSource.WHATSAPP, " Zé ",
				"923 111 222", "", 30_000L, null);
		BookingResponse response = service.log(host.getId(), hotel.getId(), logged);
		assertThat(response.status()).isEqualTo(BookingStatus.CONFIRMED);
		assertThat(response.guestName()).isEqualTo("Zé");
		assertThat(response.guestPhone()).isEqualTo("+244923111222");
		assertThat(response.total()).isEqualTo(30_000);

		quote(QuoteResponse.Reason.TOO_MANY_GUESTS, null);
		refused("booking.tooManyGuests", () -> service.log(host.getId(), hotel.getId(), logged));
	}

	@Test
	void theExpiryJobLeavesAnsweredRequestsAlone() {
		Booking b = existing(1);
		service.expireIfLapsed(b.getId());
		assertThat(b.getStatus()).isEqualTo(BookingStatus.REQUESTED);
		verifyNoInteractions(events);
	}

}
