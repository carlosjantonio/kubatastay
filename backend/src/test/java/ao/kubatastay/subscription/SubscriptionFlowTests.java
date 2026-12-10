package ao.kubatastay.subscription;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import ao.kubatastay.TestcontainersConfiguration;
import ao.kubatastay.booking.BookingResponse;
import ao.kubatastay.booking.BookingService;
import ao.kubatastay.booking.BookingSource;
import ao.kubatastay.booking.LoggedBookingRequest;
import ao.kubatastay.notification.EmailSender;
import ao.kubatastay.property.Fixtures;
import ao.kubatastay.property.Property;
import ao.kubatastay.property.PropertyRepository;
import ao.kubatastay.property.PropertyService;
import ao.kubatastay.subscription.SubscriptionResponse.Status;
import ao.kubatastay.user.Role;
import ao.kubatastay.user.User;
import ao.kubatastay.user.UserRepository;

/** Needs Docker: the trial and the month's numbers against PostgreSQL 18. */
@Tag("db")
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class SubscriptionFlowTests {

	@Autowired
	SubscriptionService service;

	@Autowired
	PropertyService propertyService;

	@Autowired
	BookingService bookings;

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

	private UUID user(Role role) {
		UUID unique = UUID.randomUUID();
		return users.save(new User("Ana Silva", unique + "@example.ao",
				"+2449" + String.valueOf(Math.abs(unique.getMostSignificantBits())).substring(0, 8), "x", Set.of(role)))
			.getId();
	}

	private Property waiting(UUID owner) {
		jdbc.update("""
				INSERT INTO host_verifications (owner_id, status, id_type, id_content_type, proof_content_type, submitted_at)
				VALUES (?, 'APPROVED', 'BI', 'image/png', 'image/png', now()) ON CONFLICT DO NOTHING
				""", owner);
		Property p = Fixtures.readyHotel(owner);
		p.submitForReview();
		return properties.save(p);
	}

	@Test
	void onlyTheFirstApprovalStartsTheTrial() {
		UUID owner = user(Role.HOST);
		UUID admin = user(Role.ADMIN);
		UUID first = waiting(owner).getId();
		UUID second = waiting(owner).getId();
		assertThat(service.get(owner).status()).isEqualTo(Status.NOT_STARTED);

		propertyService.approve(admin, first);
		LocalDate end = LocalDate.now(clock).plusMonths(3);
		assertThat(service.get(owner).trialEndsOn()).isEqualTo(end);
		assertThat(service.get(owner).usage().liveListings()).isEqualTo(1);

		jdbc.update("UPDATE owner_trials SET started_on = started_on - 100, ends_on = current_date - 5 WHERE owner_id = ?", owner);
		propertyService.approve(admin, second);
		assertThat(service.get(owner).status()).isEqualTo(Status.TRIAL_ENDED);
		assertThat(service.get(owner).usage().liveListings()).isEqualTo(2);
	}

	@Test
	void countsThisMonthsConfirmedBookingsOfThisOwnerOnly() {
		UUID owner = user(Role.HOST);
		Property hotel = waiting(owner);
		propertyService.approve(user(Role.ADMIN), hotel.getId());
		log(owner, hotel, 5, 50_000);
		UUID cancelled = log(owner, hotel, 10, 70_000).id();
		UUID lastMonth = log(owner, hotel, 15, 90_000).id();
		log(owner, hotel, 20, 30_000);
		bookings.cancelAsHost(owner, cancelled, null);
		jdbc.update("UPDATE bookings SET confirmed_at = date_trunc('month', confirmed_at) - interval '2 days' WHERE id = ?", lastMonth);

		assertThat(service.get(owner).usage().confirmedBookings()).isEqualTo(2);
		assertThat(service.get(owner).usage().confirmedTotal()).isEqualTo(80_000);
		assertThat(service.get(user(Role.HOST)).usage().confirmedBookings()).isZero();
	}

	private BookingResponse log(UUID owner, Property hotel, int inDays, long total) {
		LocalDate day = LocalDate.now(clock).plusDays(inDays);
		return bookings.log(owner, hotel.getId(), new LoggedBookingRequest(hotel.getRoomTypes().getFirst().getId(), day,
				day.plusDays(1), 1, 1, BookingSource.PHONE, "Zé", null, null, total, null));
	}

}
