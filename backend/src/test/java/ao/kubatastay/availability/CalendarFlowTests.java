package ao.kubatastay.availability;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import ao.kubatastay.TestcontainersConfiguration;
import ao.kubatastay.availability.CalendarChangeRequest.Action;
import ao.kubatastay.availability.QuoteResponse.Reason;
import ao.kubatastay.property.Fixtures;
import ao.kubatastay.property.Property;
import ao.kubatastay.property.PropertyRepository;
import ao.kubatastay.property.PropertyService;

/** Needs Docker: the SQL that changes ranges of nights, against PostgreSQL 18. */
@Tag("db")
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class CalendarFlowTests {

	@Autowired
	CalendarService service;

	@Autowired
	PropertyService propertyService;

	@Autowired
	PropertyRepository properties;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	Clock clock;

	UUID owner;

	LocalDate today;

	@BeforeEach
	void owner() {
		owner = UUID.randomUUID();
		today = LocalDate.now(clock);
		String unique = owner.toString().substring(0, 8);
		jdbc.update("""
				INSERT INTO users (id, email, phone, password_hash, full_name)
				VALUES (?, ?, ?, 'x', 'Ana')
				""", owner, unique + "@example.ao", "+244" + Math.abs(owner.getLeastSignificantBits() % 1_000_000_000L));
	}

	private Property live(Property p) {
		p.submitForReview();
		p.approve(null);
		return properties.save(p);
	}

	private int rows(Property p) {
		return jdbc.queryForObject("SELECT count(*) FROM calendar_days WHERE property_id = ?", Integer.class, p.getId());
	}

	@Test
	void hotelRoomPricesAndAvailabilityPerNight() {
		Property hotel = live(Fixtures.readyHotel(owner));
		UUID id = hotel.getId();
		UUID room = hotel.getRoomTypes().getFirst().getId();
		assertThat(service.quote(id, room, today, today.plusDays(2), 1, 1).reason()).isEqualTo(Reason.NO_PRICE);

		service.savePricing(owner, id, new PricingRequest(room, 40_000L, null, 1, 5_000L));
		service.savePricing(owner, id, new PricingRequest(room, 50_000L, null, 1, 5_000L));
		assertThat(service.quote(id, room, today, today.plusDays(2), 1, 1).total()).isEqualTo(105_000);

		// Price and availability of the same nights are kept apart
		service.change(owner, id, new CalendarChangeRequest(room, today, today.plusDays(2), Action.SET_PRICE, 70_000L, null));
		service.change(owner, id, new CalendarChangeRequest(room, today.plusDays(1), today.plusDays(3), Action.SET_AVAILABILITY, null, 1));
		service.change(owner, id, new CalendarChangeRequest(room, today, today, Action.SET_PRICE, 80_000L, null));
		assertThat(rows(hotel)).isEqualTo(4);
		assertThat(service.quote(id, room, today, today.plusDays(2), 1, 1).total()).isEqualTo(155_000);
		assertThat(service.quote(id, room, today, today.plusDays(2), 2, 2).reason()).isEqualTo(Reason.NOT_AVAILABLE);

		service.change(owner, id, new CalendarChangeRequest(room, today, today.plusDays(3), Action.RESET, null, null));
		assertThat(rows(hotel)).isZero();

		// Deleting the room type takes its prices and nights with it
		service.change(owner, id, new CalendarChangeRequest(room, today, today, Action.SET_PRICE, 80_000L, null));
		propertyService.deleteRoomType(owner, id, room);
		assertThat(rows(hotel)).isZero();
		assertThat(service.getPublic(id, today, today).units()).isEmpty();
	}

	@Test
	void aHomeHasOneCalendarWithoutARoomType() {
		Property home = new Property(owner, Fixtures.home(6));
		for (int i = 0; i < Property.MIN_PHOTOS; i++) {
			UUID photo = UUID.randomUUID();
			home.addPhoto(photo, home.getId() + "/" + photo + ".jpg", "image/jpeg", 10);
		}
		live(home);
		UUID id = home.getId();
		service.savePricing(owner, id, new PricingRequest(null, 90_000L, null, 2, 0L));

		// Twice, to prove the same night is never stored twice
		for (int i = 0; i < 2; i++) {
			service.change(owner, id, new CalendarChangeRequest(null, today.plusDays(5), today.plusDays(6), Action.SET_AVAILABILITY, null, 0));
		}
		assertThat(rows(home)).isEqualTo(2);
		assertThat(service.quote(id, null, today.plusDays(3), today.plusDays(5), 1, 2).total()).isEqualTo(180_000);
		assertThat(service.quote(id, null, today.plusDays(4), today.plusDays(6), 1, 2).reason())
			.isEqualTo(Reason.NOT_AVAILABLE);

		service.change(owner, id, new CalendarChangeRequest(null, today.plusDays(5), today.plusDays(6), Action.RESET, null, null));
		assertThat(rows(home)).isZero();
	}

}
