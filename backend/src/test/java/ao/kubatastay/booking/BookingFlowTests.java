package ao.kubatastay.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import ao.kubatastay.TestcontainersConfiguration;
import ao.kubatastay.availability.CalendarService;
import ao.kubatastay.availability.PricingRequest;
import ao.kubatastay.common.web.ApiException;
import ao.kubatastay.notification.EmailSender;
import ao.kubatastay.property.Fixtures;
import ao.kubatastay.property.Property;
import ao.kubatastay.property.PropertyRepository;
import ao.kubatastay.property.PropertyService;
import ao.kubatastay.property.RoomTypeRequest;
import ao.kubatastay.user.Role;
import ao.kubatastay.user.User;
import ao.kubatastay.user.UserRepository;

/** Needs Docker: bookings against PostgreSQL 18, with real transactions. Emails go to a mock. */
@Tag("db")
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class BookingFlowTests {

	@Autowired
	BookingService service;

	@Autowired
	BookingJobs jobs;

	@Autowired
	CalendarService calendar;

	@Autowired
	PropertyService propertyService;

	@Autowired
	PropertyRepository properties;

	@Autowired
	UserRepository users;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	Clock clock;

	@MockitoBean
	EmailSender email;

	User host;

	User guest;

	Property hotel;

	UUID room;

	LocalDate day;

	@BeforeEach
	void aHotelWithTwoDoubles() {
		host = user("Ana Silva", Role.HOST);
		guest = user("Rui Neto", Role.GUEST);
		day = LocalDate.now(clock).plusDays(20);
		Property p = Fixtures.readyHotel(host.getId());
		p.submitForReview();
		p.approve(null);
		hotel = properties.save(p);
		room = hotel.getRoomTypes().getFirst().getId();
		propertyService.updateRoomType(host.getId(), hotel.getId(), room, new RoomTypeRequest("Duplo", "", 2, "", 2));
		calendar.savePricing(host.getId(), hotel.getId(), new PricingRequest(room, 40_000L, null, 1, 0L));
	}

	private User user(String name, Role role) {
		UUID unique = UUID.randomUUID();
		User user = new User(name, unique + "@example.ao", "+2449" + String.valueOf(Math.abs(unique.getMostSignificantBits())).substring(0, 8),
				"x", Set.of(role));
		user.markPhoneVerified();
		return users.save(user);
	}

	private BookingResponse request(User who, LocalDate from, int nights, int rooms) {
		return service.request(who.getId(), new BookingRequest(hotel.getId(), room, from, from.plusDays(nights), rooms, 1,
				40_000L * nights * rooms, "Olá"));
	}

	private int free(LocalDate night) {
		return calendar.getMine(host.getId(), hotel.getId(), night, night)
			.units()
			.getFirst()
			.nights()
			.getFirst()
			.availableUnits();
	}

	private static void refused(String code, ThrowingCallable step) {
		assertThatThrownBy(step).isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo(code));
	}

	@Test
	void requestConfirmCancel() {
		BookingResponse booking = request(guest, day, 2, 1);
		verify(email, timeout(5000)).send(eq(host.getEmail()), contains("Novo pedido"), any());
		verify(email, timeout(5000)).send(eq(guest.getEmail()), contains("Recebemos"), any());
		assertThat(free(day)).isEqualTo(2);
		refused("booking.duplicate", () -> request(guest, day.plusDays(1), 1, 1));

		service.confirm(host.getId(), booking.id());
		verify(email, timeout(5000)).send(eq(guest.getEmail()), contains("Reserva confirmada"), contains("Morada"));
		assertThat(free(day)).isEqualTo(1);
		assertThat(free(day.plusDays(1))).isEqualTo(1);
		assertThat(free(day.plusDays(2))).isEqualTo(2);
		assertThat(service.listForHost(host.getId())).extracting(BookingResponse::guestPhone).containsExactly(guest.getPhone());

		service.cancelAsGuest(guest.getId(), booking.id(), null);
		assertThat(free(day)).isEqualTo(2);
		assertThat(service.listForGuest(guest.getId())).extracting(BookingResponse::status)
			.containsExactly(BookingStatus.CANCELLED);
	}

	@Test
	void ownersConfirmingAtTheSameMomentNeverSellARoomTwice() throws Exception {
		List<BookingResponse> requests = new ArrayList<>();
		for (int i = 0; i < 6; i++) {
			requests.add(request(user("Hóspede " + i, Role.GUEST), day, 2, 1));
		}
		List<Callable<Boolean>> confirmations = requests.stream().<Callable<Boolean>>map(b -> () -> {
			try {
				service.confirm(host.getId(), b.id());
				return true;
			}
			catch (ApiException ex) {
				assertThat(ex.getCode()).isEqualTo("booking.noRooms");
				return false;
			}
		}).toList();
		int confirmed = 0;
		try (var pool = Executors.newFixedThreadPool(6)) {
			for (Future<Boolean> result : pool.invokeAll(confirmations)) {
				confirmed += result.get() ? 1 : 0;
			}
		}
		assertThat(confirmed).isEqualTo(2);
		assertThat(free(day)).isZero();
		refused("booking.unavailable", () -> request(guest, day, 2, 1));
	}

	@Test
	void theDatabaseItselfRefusesADoubleBooking() {
		service.confirm(host.getId(), request(guest, day, 2, 1).id());
		UUID second = request(user("Eva Dias", Role.GUEST), day, 2, 1).id();
		String insert = "INSERT INTO booked_rooms (booking_id, unit_id, unit_no, stay) VALUES (?, ?, 1, daterange(?, ?))";
		assertThatThrownBy(() -> jdbc.update(insert, second, room, day.plusDays(1), day.plusDays(3)))
			.isInstanceOf(DataIntegrityViolationException.class)
			.hasMessageContaining("booked_rooms_no_double_booking");
		// The day of check-out is free
		assertThat(jdbc.update(insert, second, room, day.plusDays(2), day.plusDays(3))).isEqualTo(1);
	}

	@Test
	void writtenDownStaysAreMovedAroundToFitTheLastGap() {
		log(day, day.plusDays(2));
		log(day.plusDays(3), day.plusDays(5));
		log(day.plusDays(2), day.plusDays(4));
		log(day, day.plusDays(2));
		refused("booking.noRooms", () -> log(day.plusDays(1), day.plusDays(2)));
		assertThat(free(day.plusDays(3))).isZero();
		verify(email, never()).send(eq(guest.getEmail()), any(), any());
	}

	private void log(LocalDate from, LocalDate to) {
		service.log(host.getId(), hotel.getId(), new LoggedBookingRequest(room, from, to, 1, 1, BookingSource.PHONE, "Zé",
				null, null, null, null));
	}

	@Test
	void bookedRoomTypesAreProtected() {
		request(guest, day, 1, 1);
		log(day, day.plusDays(1));
		log(day, day.plusDays(1));
		refused("property.roomType.hasBookings", () -> propertyService.deleteRoomType(host.getId(), hotel.getId(), room));
		refused("property.roomType.booked", () -> propertyService.updateRoomType(host.getId(), hotel.getId(), room,
				new RoomTypeRequest("Duplo", "", 2, "", 1)));
	}

	@Test
	void theJobExpiresUnansweredRequestsAndClosesFinishedStays() {
		BookingResponse lapsed = request(guest, day, 1, 1);
		jdbc.update("UPDATE bookings SET expires_at = now() - interval '1 minute' WHERE id = ?", lapsed.id());
		BookingResponse stay = request(user("Eva Dias", Role.GUEST), day, 1, 1);
		service.confirm(host.getId(), stay.id());
		jdbc.update("UPDATE bookings SET status = 'CHECKED_IN', check_in = ?, check_out = ? WHERE id = ?",
				LocalDate.now(clock).minusDays(3), LocalDate.now(clock).minusDays(1), stay.id());

		jobs.run();

		assertThat(service.getForGuest(guest.getId(), lapsed.id()).status()).isEqualTo(BookingStatus.EXPIRED);
		verify(email, timeout(5000)).send(eq(guest.getEmail()), contains("expirou"), any());
		assertThat(jdbc.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, stay.id()))
			.isEqualTo("COMPLETED");
		refused("booking.expired", () -> service.confirm(host.getId(), lapsed.id()));
	}

}
