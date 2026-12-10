package ao.kubatastay.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.support.ResourceBundleMessageSource;

import ao.kubatastay.booking.BookingEvent.Type;
import ao.kubatastay.notification.EmailSender;
import ao.kubatastay.property.Fixtures;
import ao.kubatastay.property.Property;
import ao.kubatastay.property.PropertyRepository;
import ao.kubatastay.user.Role;
import ao.kubatastay.user.User;
import ao.kubatastay.user.UserRepository;

/** What the emails say, with the real texts. Nothing is sent; no database. */
class BookingEmailsTests {

	static final Instant NOW = Instant.parse("2027-01-04T09:00:00Z");

	final BookingRepository bookings = mock();

	final PropertyRepository properties = mock();

	final UserRepository users = mock();

	final EmailSender email = mock();

	final User host = new User("Ana Silva", "ana@example.ao", "+244923000002", "x", Set.of(Role.HOST));

	final User guest = new User("Rui Neto", "rui@example.ao", "+244923000001", "x", Set.of(Role.GUEST));

	final Property hotel = Fixtures.readyHotel(host.getId());

	final Booking booking = Booking.requested(hotel, guest,
			new BookingRequest(hotel.getId(), hotel.getRoomTypes().getFirst().getId(), LocalDate.of(2027, 1, 7),
					LocalDate.of(2027, 1, 9), 1, 2, 1_280_000L, "Chegamos tarde"),
			1_280_000, NOW, NOW.plusSeconds(86_400));

	BookingEmails emails;

	@BeforeEach
	void setUp() {
		var messages = new ResourceBundleMessageSource();
		messages.setBasename("i18n/messages");
		messages.setDefaultEncoding("UTF-8");
		messages.setFallbackToSystemLocale(false);
		emails = new BookingEmails(bookings, properties, users, email, messages, "http://localhost:5173");
		when(bookings.findById(booking.getId())).thenReturn(Optional.of(booking));
		when(properties.findById(hotel.getId())).thenReturn(Optional.of(hotel));
		when(users.findById(host.getId())).thenReturn(Optional.of(host));
		when(users.findById(guest.getId())).thenReturn(Optional.of(guest));
	}

	private String sentTo(String address, String subject) {
		ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
		verify(email).send(eq(address), eq(subject), body.capture());
		return body.getValue();
	}

	@Test
	void aRequestGoesToBothWithoutContacts() {
		emails.on(new BookingEvent(booking.getId(), Type.REQUESTED));
		assertThat(sentTo("ana@example.ao", "Novo pedido de reserva de Rui Neto")).contains("Olá Ana Silva",
				"Entrada 07/01/2027, saída 09/01/2027 (2 noites)", "Total: 1 280 000 Kz", "Mensagem: Chegamos tarde", "até 05/01/2027 10:00",
				"http://localhost:5173/host/bookings")
			.doesNotContain("+244923000001", "{");
		assertThat(sentTo("rui@example.ao", "Recebemos o seu pedido para Hotel Baía Azul")).contains("Quartos: 1 × Duplo",
				"Ainda não é uma reserva confirmada", "/bookings/" + booking.getId())
			.doesNotContain("Rua Major Kanhangulo", "+244923000002", "{");
	}

	@Test
	void theConfirmationHasAddressAndPhones() {
		booking.confirm(NOW);
		emails.on(new BookingEvent(booking.getId(), Type.CONFIRMED));
		assertThat(sentTo("rui@example.ao", "Reserva confirmada: Hotel Baía Azul")).contains(
				"Morada: Rua Major Kanhangulo 10", "Proprietário: Ana Silva, +244923000002",
				"Paga directamente ao proprietário na chegada.");
		assertThat(sentTo("ana@example.ao", "Reserva confirmada: Rui Neto")).contains("+244923000001");
	}

	@Test
	void onlyTheGuestHearsAboutDeclinedAndExpiredRequests() {
		emails.on(new BookingEvent(booking.getId(), Type.EXPIRED));
		booking.decline("Estamos em obras", NOW);
		emails.on(new BookingEvent(booking.getId(), Type.DECLINED));
		assertThat(sentTo("rui@example.ao", "O seu pedido para Hotel Baía Azul não foi aceite")).contains(
				"Motivo: Estamos em obras");
		sentTo("rui@example.ao", "O seu pedido para Hotel Baía Azul expirou");
		verify(email, never()).send(eq("ana@example.ao"), any(), any());
	}

	@Test
	void bothAreInvitedToReviewAFinishedStay() {
		emails.on(new BookingEvent(booking.getId(), Type.COMPLETED));
		assertThat(sentTo("ana@example.ao", "Como foi receber Rui Neto?")).contains("14 dias", "/host/bookings");
		assertThat(sentTo("rui@example.ao", "Como foi a sua estadia em Hotel Baía Azul?")).contains("14 dias",
				"/bookings/" + booking.getId());
	}

	@Test
	void everyTextExistsInBothLanguages() throws Exception {
		Properties pt = new Properties();
		Properties en = new Properties();
		try (var a = getClass().getResourceAsStream("/i18n/messages.properties");
				var b = getClass().getResourceAsStream("/i18n/messages_en.properties")) {
			pt.load(a);
			en.load(b);
		}
		assertThat(en.keySet()).isEqualTo(pt.keySet());
	}

}
