package ao.kubatastay.search;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import ao.kubatastay.TestcontainersConfiguration;
import ao.kubatastay.availability.CalendarChangeRequest;
import ao.kubatastay.availability.CalendarChangeRequest.Action;
import ao.kubatastay.availability.CalendarService;
import ao.kubatastay.availability.PricingRequest;
import ao.kubatastay.property.CancellationPolicy;
import ao.kubatastay.property.Property;
import ao.kubatastay.property.PropertyRepository;
import ao.kubatastay.property.PropertyRequest;
import ao.kubatastay.property.PropertyType;
import ao.kubatastay.property.RoomTypeRequest;

/** Needs Docker: search against PostgreSQL 18, in a made-up province so other tests do not interfere. */
@Tag("db")
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class SearchFlowTests {

	@Autowired
	SearchService search;

	@Autowired
	CalendarService calendar;

	@Autowired
	PropertyRepository properties;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	Clock clock;

	final String province = "Província " + UUID.randomUUID();

	UUID owner;

	LocalDate day;

	Property hotel;

	Property home;

	@BeforeEach
	void listings() {
		owner = UUID.randomUUID();
		day = LocalDate.now(clock).plusDays(30);
		jdbc.update("INSERT INTO users (id, email, phone, password_hash, full_name) VALUES (?, ?, ?, 'x', 'Ana')", owner,
				owner + "@example.ao", "+244" + Math.abs(owner.getLeastSignificantBits() % 1_000_000_000L));
		hotel = live(PropertyType.HOTEL, "Hotel Deserto", "Moçâmedes", "Praia das Miragens", null);
		UUID doubleRoom = hotel.getRoomTypes().getFirst().getId();
		calendar.savePricing(owner, hotel.getId(), new PricingRequest(doubleRoom, 40_000L, null, 1, 5_000L));
		home = live(PropertyType.HOME, "Casa do Mar", "Moçâmedes", "Torre do Tombo", 6);
		calendar.savePricing(owner, home.getId(), new PricingRequest(null, 60_000L, null, 2, 0L));
	}

	private Property live(PropertyType type, String title, String city, String neighbourhood, Integer maxGuests) {
		Property p = new Property(owner, new PropertyRequest(type, title, "Uma descrição com mais de trinta caracteres.", "",
				province, city, neighbourhood, "Rua 1", new BigDecimal("-15.196111"), new BigDecimal("12.152222"),
				LocalTime.of(14, 0), LocalTime.of(11, 0), CancellationPolicy.MODERATE, maxGuests, 3, 2, Set.of(), null));
		if (type.sellsRooms()) {
			p.addRoomType(new RoomTypeRequest("Duplo", "", 2, "", 2));
		}
		for (int i = 0; i < Property.MIN_PHOTOS; i++) {
			UUID photo = UUID.randomUUID();
			p.addPhoto(photo, p.getId() + "/" + photo + ".jpg", "image/jpeg", 10);
		}
		p.submitForReview();
		p.approve(null);
		return properties.save(p);
	}

	private java.util.List<String> titles(String place, LocalDate in, LocalDate out, int guests, StayType type, Long max) {
		return search.search(new SearchRequest(place + "," + province, in, out, guests, type, null, max, null, null))
			.results()
			.stream()
			.map(SearchResponse.Result::title)
			.toList();
	}

	@Test
	void placeIgnoresCaseAndAccents() {
		assertThat(titles("mocamedes", null, null, 1, null, null)).containsExactly("Hotel Deserto", "Casa do Mar");
		assertThat(titles("TORRE DO", null, null, 1, null, null)).containsExactly("Casa do Mar");
		assertThat(titles("Benguela", null, null, 1, null, null)).isEmpty();
		assertThat(titles("%", null, null, 1, null, null)).isEmpty();
	}

	@Test
	void typeGuestsAndPrice() {
		assertThat(titles("", null, null, 1, StayType.HOME, null)).containsExactly("Casa do Mar");
		assertThat(titles("", null, null, 1, StayType.ROOM, null)).containsExactly("Hotel Deserto");
		// Four guests need both doubles, 80 000 together, so the home is cheaper
		assertThat(titles("", null, null, 4, null, null)).containsExactly("Casa do Mar", "Hotel Deserto");
		assertThat(titles("", null, null, 5, null, null)).containsExactly("Casa do Mar");
		assertThat(titles("", null, null, 1, null, 50_000L)).containsExactly("Hotel Deserto");
	}

	@Test
	void datesLeaveOutClosedNightsAndShortStaysAndAgreeWithTheQuote() {
		UUID room = hotel.getRoomTypes().getFirst().getId();
		assertThat(titles("", day, day.plusDays(1), 1, null, null)).containsExactly("Hotel Deserto");
		var results = search.search(new SearchRequest(province, day, day.plusDays(2), 3, null, null, null, null, null)).results();
		assertThat(results).extracting(SearchResponse.Result::title).containsExactly("Casa do Mar", "Hotel Deserto");
		assertThat(results.get(1).rooms()).isEqualTo(2);
		assertThat(results.get(1).stayTotal())
			.isEqualTo(calendar.quote(hotel.getId(), room, day, day.plusDays(2), 2, 3).total())
			.isEqualTo(165_000);
		assertThat(results.getFirst().approxLatitude()).isEqualByComparingTo("-15.20");
		assertThat(results.getFirst().photoUrl()).startsWith("/api/v1/public/photos/");

		calendar.change(owner, hotel.getId(), new CalendarChangeRequest(room, day, day, Action.SET_AVAILABILITY, null, 0));
		assertThat(titles("", day, day.plusDays(2), 1, null, null)).containsExactly("Casa do Mar");
	}

	@Test
	void draftsAreNeverFoundAndUnpricedListingsOnlyWithoutDates() {
		properties.save(new Property(owner, new PropertyRequest(PropertyType.HOME, "Rascunho", "", "", province, "Moçâmedes",
				null, "", null, null, null, null, null, 2, null, null, Set.of(), null)));
		live(PropertyType.HOME, "Sem preço", "Moçâmedes", null, 2);
		assertThat(titles("", null, null, 1, null, null)).containsExactly("Hotel Deserto", "Casa do Mar", "Sem preço");
		assertThat(titles("", day, day.plusDays(2), 1, null, null)).containsExactly("Hotel Deserto", "Casa do Mar");
	}

}
