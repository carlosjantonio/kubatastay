package ao.kubatastay.dispute;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import ao.kubatastay.booking.Booking;
import ao.kubatastay.booking.BookingLookup;
import ao.kubatastay.booking.BookingStatus;
import ao.kubatastay.common.web.ApiException;
import ao.kubatastay.dispute.Disputes.Category;
import ao.kubatastay.dispute.Disputes.ReportRequest;
import ao.kubatastay.notification.Notices;
import ao.kubatastay.property.Fixtures;
import ao.kubatastay.property.Property;
import ao.kubatastay.property.PropertyRepository;

/** When a guest may report a problem and who hears about it, with mocked repositories; no database. */
class DisputeServiceTests {

	final DisputeRepository disputes = mock();

	final BookingLookup bookings = mock();

	final PropertyRepository properties = mock();

	final Notices notices = mock();

	final UUID guest = UUID.randomUUID();

	final UUID host = UUID.randomUUID();

	final UUID id = UUID.randomUUID();

	final Property hotel = Fixtures.readyHotel(host);

	final Booking booking = mock();

	final ReportRequest noKey = new ReportRequest(Category.NO_ACCESS, " Ninguém abre a porta ");

	@BeforeEach
	void aStayFromThe14th() {
		when(booking.getGuestId()).thenReturn(guest);
		when(booking.getGuestName()).thenReturn("Rui Neto");
		when(booking.getPropertyId()).thenReturn(hotel.getId());
		when(booking.getCheckIn()).thenReturn(LocalDate.of(2027, 1, 14));
		when(booking.getStatus()).thenReturn(BookingStatus.CONFIRMED);
		when(bookings.find(id)).thenReturn(Optional.of(booking));
		when(properties.findById(hotel.getId())).thenReturn(Optional.of(hotel));
	}

	private DisputeService at(String instant) {
		return new DisputeService(disputes, bookings, properties, notices,
				Clock.fixed(Instant.parse(instant), ZoneId.of("Africa/Luanda")));
	}

	private static void refused(String code, ThrowingCallable step) {
		assertThatThrownBy(step).isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo(code));
	}

	@Test
	void openOnTheArrivalDayAndTheDayAfter() {
		assertThat(at("2027-01-13T22:59:00Z").get(guest, id).canReport()).isFalse();
		assertThat(at("2027-01-13T23:00:00Z").get(guest, id).canReport()).isTrue();
		assertThat(at("2027-01-15T22:59:00Z").get(guest, id).canReport()).isTrue();
		refused("dispute.closed", () -> at("2027-01-15T23:00:00Z").report(guest, id, noKey));
		when(booking.getStatus()).thenReturn(BookingStatus.CANCELLED);
		assertThat(at("2027-01-14T12:00:00Z").get(guest, id).canReport()).isFalse();
	}

	@Test
	void theOwnerAndEveryAdminAreTold() {
		UUID admin = UUID.randomUUID();
		when(disputes.add(eq(id), any(), any())).thenReturn(true);
		when(disputes.findAdmins()).thenReturn(List.of(admin));
		at("2027-01-14T12:00:00Z").report(guest, id, noKey);
		verify(notices).send(host, "dispute.opened.host", "/host/bookings", "Rui Neto", hotel.getTitle(), "Ninguém abre a porta");
		verify(notices).send(admin, "dispute.opened.admin", "/admin/disputes", "Rui Neto", hotel.getTitle(), "Ninguém abre a porta");
	}

	@Test
	void onlyTheGuestAndOnlyOnce() {
		DisputeService service = at("2027-01-14T12:00:00Z");
		refused("booking.notFound", () -> service.report(host, id, noKey));
		refused("booking.notFound", () -> service.get(UUID.randomUUID(), id));
		refused("dispute.exists", () -> service.report(guest, id, noKey));
		refused("dispute.notFound", () -> service.resolve(host, UUID.randomUUID(), "Resolvido"));
	}

}
