package ao.kubatastay.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import ao.kubatastay.TestcontainersConfiguration;
import ao.kubatastay.availability.CalendarService;
import ao.kubatastay.availability.PricingRequest;
import ao.kubatastay.booking.BookingRequest;
import ao.kubatastay.booking.BookingService;
import ao.kubatastay.booking.BookingStatus;
import ao.kubatastay.common.web.ApiException;
import ao.kubatastay.dispute.DisputeService;
import ao.kubatastay.dispute.Disputes.Category;
import ao.kubatastay.dispute.Disputes.ForAdmin;
import ao.kubatastay.dispute.Disputes.ReportRequest;
import ao.kubatastay.notification.EmailSender;
import ao.kubatastay.property.Fixtures;
import ao.kubatastay.property.ListingStatus;
import ao.kubatastay.property.Property;
import ao.kubatastay.property.PropertyRepository;
import ao.kubatastay.property.PropertyService;
import ao.kubatastay.review.ReviewService;
import ao.kubatastay.subscription.SubscriptionService;
import ao.kubatastay.user.Role;
import ao.kubatastay.user.User;
import ao.kubatastay.user.UserRepository;
import ao.kubatastay.verification.Verification.Document;
import ao.kubatastay.verification.Verification.IdType;
import ao.kubatastay.verification.Verification.Status;
import ao.kubatastay.verification.VerificationService;

/** Needs Docker: an admin's work against PostgreSQL 18. Emails go to a mock, documents to a temporary folder. */
@Tag("db")
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class AdminFlowTests {

	@TempDir
	static Path documents;

	@DynamicPropertySource
	static void folder(DynamicPropertyRegistry registry) {
		registry.add("kubatastay.documents.dir", () -> documents.toString());
	}

	@Autowired
	AdminRepository overview;

	@Autowired
	VerificationService verifications;

	@Autowired
	DisputeService disputes;

	@Autowired
	PropertyService propertyService;

	@Autowired
	BookingService bookings;

	@Autowired
	ReviewService reviews;

	@Autowired
	SubscriptionService subscriptions;

	@Autowired
	CalendarService calendar;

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

	UUID admin;

	Property hotel;

	@BeforeEach
	void aListingWaitingForReview() {
		host = user("Ana " + UUID.randomUUID(), Role.HOST);
		guest = user("Rui Neto", Role.GUEST);
		admin = user("Admin", Role.ADMIN).getId();
		Property p = Fixtures.readyHotel(host.getId());
		p.submitForReview();
		hotel = properties.save(p);
	}

	private User user(String name, Role role) {
		UUID unique = UUID.randomUUID();
		User user = new User(name, unique + "@example.ao",
				"+2449" + String.valueOf(Math.abs(unique.getMostSignificantBits())).substring(0, 8), "x", Set.of(role));
		user.markPhoneVerified();
		return users.save(user);
	}

	private void sendDocuments() {
		verifications.submit(host.getId(), IdType.BI, new MockMultipartFile("id", Fixtures.JPEG),
				new MockMultipartFile("proof", "%PDF-1.7".getBytes()));
	}

	private void goLive() {
		sendDocuments();
		verifications.approve(admin, host.getId());
		propertyService.approve(admin, hotel.getId());
	}

	private UUID request(LocalDate from) {
		UUID room = hotel.getRoomTypes().getFirst().getId();
		calendar.savePricing(host.getId(), hotel.getId(), new PricingRequest(room, 40_000L, null, 1, 0L));
		return bookings.request(guest.getId(), new BookingRequest(hotel.getId(), room, from, from.plusDays(1), 1, 1, 40_000L, ""))
			.id();
	}

	private static void refused(String code, ThrowingCallable step) {
		assertThatThrownBy(step).isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo(code));
	}

	@Test
	void documentsComeBeforeTheFirstListing() throws Exception {
		refused("property.owner.unverified", () -> propertyService.approve(admin, hotel.getId()));
		sendDocuments();
		refused("verification.alreadySent", this::sendDocuments);
		assertThat(verifications.list(Status.PENDING)).anyMatch(v -> v.ownerId().equals(host.getId()));
		try (var in = verifications.open(admin, host.getId(), Document.ID).content()) {
			assertThat(in.readAllBytes()).isEqualTo(Fixtures.JPEG);
		}

		verifications.reject(admin, host.getId(), "Foto desfocada");
		verify(email, timeout(5000)).send(eq(host.getEmail()), contains("outros documentos"), contains("Foto desfocada"));
		assertThat(verifications.get(host.getId()).rejectionReason()).isEqualTo("Foto desfocada");
		refused("verification.notFound", () -> verifications.open(admin, host.getId(), Document.PROOF));

		goLive();
		verify(email, timeout(5000)).send(eq(host.getEmail()), contains("está publicado"), any());
		assertThat(propertyService.listByStatus(ListingStatus.APPROVED))
			.anyMatch(l -> l.property().id().equals(hotel.getId()) && l.owner().verified());
	}

	@Test
	void aProblemIsReportedTheListingPausedAndTheMatterSettled() {
		goLive();
		UUID stay = request(LocalDate.now(clock));
		bookings.confirm(host.getId(), stay);
		UUID later = request(LocalDate.now(clock).plusDays(9));
		int open = overview.overview().openDisputes();

		disputes.report(guest.getId(), stay, new ReportRequest(Category.NO_ACCESS, "Ninguém abre a porta"));
		refused("dispute.exists", () -> disputes.report(guest.getId(), stay, new ReportRequest(Category.OTHER, "Outra vez")));
		verify(email, timeout(5000)).send(eq(host.getEmail()), contains("comunicou um problema"), contains("Ninguém abre"));
		assertThat(overview.overview().openDisputes()).isEqualTo(open + 1);
		ForAdmin dispute = disputes.list(true).stream().filter(d -> d.bookingId().equals(stay)).findFirst().orElseThrow();
		assertThat(dispute.hostPhone()).isEqualTo(host.getPhone());
		assertThat(dispute.guestPhone()).isEqualTo(guest.getPhone());

		propertyService.pause(admin, hotel.getId(), "Até resolver o problema");
		refused("property.notFound", () -> propertyService.getPublic(hotel.getId()));
		refused("booking.listingPaused", () -> bookings.confirm(host.getId(), later));
		assertThat(bookings.getForGuest(guest.getId(), stay).status()).isEqualTo(BookingStatus.CONFIRMED);
		propertyService.resume(hotel.getId());
		assertThat(propertyService.getPublic(hotel.getId()).id()).isEqualTo(hotel.getId());
		assertThat(bookings.confirm(host.getId(), later).status()).isEqualTo(BookingStatus.CONFIRMED);

		disputes.resolve(admin, dispute.id(), "O proprietário abriu a porta");
		refused("dispute.resolved", () -> disputes.resolve(admin, dispute.id(), "De novo"));
		assertThat(disputes.get(guest.getId(), stay).report().resolution()).isEqualTo("O proprietário abriu a porta");
		verify(email, timeout(5000)).send(eq(guest.getEmail()), contains("Problema resolvido"), contains("abriu a porta"));
		assertThat(disputes.list(false)).anyMatch(d -> d.id().equals(dispute.id()));
	}

	@Test
	void findsOwnersAndBookingsAndChangesTrials() {
		refused("subscription.trial.notStarted",
				() -> subscriptions.changeTrialEnd(admin, host.getId(), LocalDate.now(clock).plusMonths(6)));
		goLive();
		UUID stay = request(LocalDate.now(clock).plusDays(3));
		bookings.confirm(host.getId(), stay);
		LocalDate end = LocalDate.now(clock).plusMonths(6);
		subscriptions.changeTrialEnd(admin, host.getId(), end);
		refused("subscription.trial.date",
				() -> subscriptions.changeTrialEnd(admin, host.getId(), LocalDate.now(clock).minusDays(1)));

		var owners = overview.owners(host.getFullName().toUpperCase(), 0);
		assertThat(owners.total()).isEqualTo(1);
		assertThat(owners.items().getFirst()).satisfies(o -> {
			assertThat(o.verification()).isEqualTo("APPROVED");
			assertThat(o.trialEndsOn()).isEqualTo(end);
			assertThat(o.liveListings()).isEqualTo(1);
			assertThat(o.confirmedThisMonth()).isEqualTo(1);
		});
		assertThat(overview.bookings(host.getEmail(), null, 0).items()).singleElement()
			.satisfies(b -> assertThat(b.guestPhone()).isEqualTo(guest.getPhone()));
		assertThat(overview.bookings(host.getEmail(), BookingStatus.CANCELLED, 0).total()).isZero();
		assertThat(overview.bookings("%", null, 0).total()).isZero();
	}

	@Test
	void aRemovedReviewLeavesOnlyANote() {
		goLive();
		UUID stay = request(LocalDate.now(clock).plusDays(3));
		jdbc.update("UPDATE bookings SET status = 'COMPLETED', completed_at = now() - interval '20 days' WHERE id = ?", stay);
		UUID review = UUID.randomUUID();
		jdbc.update("INSERT INTO reviews (id, booking_id, author, rating, body) VALUES (?, ?, 'GUEST', 1, 'Insultos')", review, stay);
		assertThat(reviews.ofProperty(hotel.getId(), 0).rating().count()).isEqualTo(1);

		reviews.hide(admin, review);
		reviews.hide(admin, review);
		var page = reviews.ofProperty(hotel.getId(), 0);
		assertThat(page.rating().count()).isZero();
		assertThat(page.reviews()).isEmpty();
		assertThat(page.removed()).isEqualTo(1);
		assertThat(reviews.forGuest(guest.getId()).getFirst().removed()).isTrue();
		refused("review.notFound", () -> reviews.hide(admin, UUID.randomUUID()));
	}

}
