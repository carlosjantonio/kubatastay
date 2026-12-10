package ao.kubatastay.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Set;
import java.util.UUID;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import ao.kubatastay.TestcontainersConfiguration;
import ao.kubatastay.booking.Booking.Party;
import ao.kubatastay.common.web.ApiException;
import ao.kubatastay.property.Fixtures;
import ao.kubatastay.property.Property;
import ao.kubatastay.property.PropertyRepository;
import ao.kubatastay.review.Reviews.Review;
import ao.kubatastay.search.SearchRequest;
import ao.kubatastay.search.SearchResponse;
import ao.kubatastay.search.SearchService;
import ao.kubatastay.user.Role;
import ao.kubatastay.user.User;
import ao.kubatastay.user.UserRepository;

/** Needs Docker: who sees which review when, against PostgreSQL 18. */
@Tag("db")
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class ReviewFlowTests {

	@Autowired
	ReviewService service;

	@Autowired
	SearchService search;

	@Autowired
	PropertyRepository properties;

	@Autowired
	UserRepository users;

	@Autowired
	JdbcTemplate jdbc;

	UUID host;

	UUID guest;

	Property hotel;

	@BeforeEach
	void people() {
		host = user("Ana Silva", Role.HOST);
		guest = user("Rui Neto", Role.GUEST);
		hotel = hotel(host);
	}

	private UUID user(String name, Role role) {
		UUID unique = UUID.randomUUID();
		return users.save(new User(name, unique + "@example.ao",
				"+2449" + String.valueOf(Math.abs(unique.getMostSignificantBits())).substring(0, 8), "x", Set.of(role)))
			.getId();
	}

	private Property hotel(UUID owner) {
		Property p = Fixtures.readyHotel(owner);
		p.submitForReview();
		p.approve(null);
		return properties.save(p);
	}

	/** A booking in this state; a finished one ended daysAgo. */
	private UUID booking(Property where, UUID who, String status, int daysAgo) {
		UUID id = UUID.randomUUID();
		jdbc.update("""
				INSERT INTO bookings (id, property_id, room_type_id, guest_id, guest_name, guest_email, guest_phone, source, status,
				                      check_in, check_out, rooms, guests, total, cancellation_policy, expires_at, completed_at)
				VALUES (?, ?, ?, ?, 'Rui', 'x@example.ao', '+244923000000', 'APP', ?, current_date - 30, current_date - 29,
				        1, 1, 1000, 'MODERATE', now(), CASE WHEN ? = 'COMPLETED' THEN now() - make_interval(days => ?) END)
				""", id, where.getId(), where.getRoomTypes().getFirst().getId(), who, status, status, daysAgo);
		return id;
	}

	private static void refused(String code, ThrowingCallable step) {
		assertThatThrownBy(step).isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo(code));
	}

	@Test
	void bothReviewsAppearTogether() {
		UUID stay = booking(hotel, guest, "COMPLETED", 1);
		var mine = service.write(Party.GUEST, guest, stay, new ReviewRequest(4, "Bom pequeno-almoço."));
		assertThat(mine.published()).isFalse();
		assertThat(service.ofProperty(hotel.getId(), 0).rating().count()).isZero();
		assertThat(service.forHost(host).bookings()).singleElement().satisfies(b -> {
			assertThat(b.theirs()).isNull();
			assertThat(b.canReview()).isTrue();
		});
		refused("review.notFound", () -> service.reply(host, mine.mine().id(), "Obrigada"));
		refused("review.exists", () -> service.write(Party.GUEST, guest, stay, new ReviewRequest(1, "Outra")));

		var theirs = service.write(Party.HOST, host, stay, new ReviewRequest(5, "Hóspede simpático."));
		assertThat(theirs.published()).isTrue();
		assertThat(theirs.theirs().text()).isEqualTo("Bom pequeno-almoço.");
		Reviews.Page page = service.ofProperty(hotel.getId(), 0);
		assertThat(page.rating().average()).isEqualByComparingTo("4");
		assertThat(page.reviews()).extracting(Review::authorName).containsExactly("Rui");
		assertThat(service.forGuest(guest).getFirst().theirs().authorName()).isEqualTo("Ana");

		UUID review = page.reviews().getFirst().id();
		refused("review.notFound", () -> service.reply(user("Eva Dias", Role.HOST), review, "Olá"));
		service.reply(host, review, "Volte sempre!");
		refused("review.reply.exists", () -> service.reply(host, review, "Outra vez"));
		assertThat(service.ofProperty(hotel.getId(), 0).reviews().getFirst().reply()).isEqualTo("Volte sempre!");
	}

	@Test
	void aSingleReviewAppearsWhenTheTimeIsUp() {
		UUID stay = booking(hotel, guest, "COMPLETED", 13);
		service.write(Party.GUEST, guest, stay, new ReviewRequest(2, "Muito barulho."));
		assertThat(service.ofProperty(hotel.getId(), 0).reviews()).isEmpty();

		jdbc.update("UPDATE bookings SET completed_at = completed_at - interval '1 day' WHERE id = ?", stay);
		assertThat(service.ofProperty(hotel.getId(), 0).reviews()).hasSize(1);
		assertThat(service.forHost(host).bookings().getFirst().theirs().rating()).isEqualTo(2);
		refused("review.tooLate", () -> service.write(Party.HOST, host, stay, new ReviewRequest(1, "Vingança")));
	}

	@Test
	void onlyFinishedStaysOfYourOwn() {
		ReviewRequest review = new ReviewRequest(5, "Óptimo");
		for (String status : new String[] { "CONFIRMED", "CHECKED_IN", "NO_SHOW", "CANCELLED" }) {
			UUID id = booking(hotel(host), guest, status, 0);
			refused("booking.notFound", () -> service.write(Party.GUEST, guest, id, review));
		}
		UUID stay = booking(hotel, guest, "COMPLETED", 1);
		refused("booking.notFound", () -> service.write(Party.GUEST, host, stay, review));
		refused("booking.notFound", () -> service.write(Party.HOST, guest, stay, review));
	}

	@Test
	void ownersSeeHowOthersRatedAGuestWhoAsksForARoom() {
		UUID stay = booking(hotel, guest, "COMPLETED", 20);
		jdbc.update("INSERT INTO reviews (id, booking_id, author, rating, body) VALUES (?, ?, 'HOST', 3, 'Deixou lixo.')",
				UUID.randomUUID(), stay);
		UUID otherHost = user("Eva Dias", Role.HOST);
		UUID request = booking(hotel(otherHost), guest, "REQUESTED", 0);
		assertThat(service.forHost(otherHost).guests()).singleElement().satisfies(g -> {
			assertThat(g.bookingId()).isEqualTo(request);
			assertThat(g.average()).isEqualByComparingTo("3");
		});
		assertThat(service.ofGuest(otherHost, request, 0).reviews()).extracting(Review::text).containsExactly("Deixou lixo.");
		refused("booking.notFound", () -> service.ofGuest(host, request, 0));
	}

	@Test
	void searchShowsTheAverage() {
		for (int rating : new int[] { 5, 4, 4 }) {
			UUID stay = booking(hotel, user("Hóspede Um", Role.GUEST), "COMPLETED", 20);
			jdbc.update("INSERT INTO reviews (id, booking_id, author, rating, body) VALUES (?, ?, 'GUEST', ?, 'Bom')",
					UUID.randomUUID(), stay, rating);
		}
		// Still hidden, so it does not count
		UUID fresh = booking(hotel, guest, "COMPLETED", 1);
		service.write(Party.GUEST, guest, fresh, new ReviewRequest(1, "Mau"));
		SearchResponse.Result result = search.search(new SearchRequest(null, null, null, null, null, null, null, 0, 50))
			.results()
			.stream()
			.filter(r -> r.id().equals(hotel.getId()))
			.findFirst()
			.orElseThrow();
		assertThat(result.rating()).isEqualByComparingTo("4.3");
		assertThat(result.reviewCount()).isEqualTo(3);
	}

}
