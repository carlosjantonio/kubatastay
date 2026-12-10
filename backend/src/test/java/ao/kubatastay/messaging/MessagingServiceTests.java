package ao.kubatastay.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import ao.kubatastay.booking.Booking;
import ao.kubatastay.booking.BookingLookup;
import ao.kubatastay.common.web.ApiException;
import ao.kubatastay.messaging.ConversationRepository.Row;
import ao.kubatastay.messaging.ConversationResponse.Side;
import ao.kubatastay.property.Fixtures;
import ao.kubatastay.property.ListingStatus;
import ao.kubatastay.property.Property;
import ao.kubatastay.property.PropertyRepository;
import ao.kubatastay.user.Role;
import ao.kubatastay.user.User;
import ao.kubatastay.user.UserRepository;

/** Who may write to whom, with mocked repositories; no database. */
class MessagingServiceTests {

	final ConversationRepository conversations = mock();

	final PropertyRepository properties = mock();

	final BookingLookup bookings = mock();

	final UserRepository users = mock();

	final MessagingService service = new MessagingService(conversations, properties, bookings, users);

	final User guest = new User("Rui Neto", "rui@example.ao", "+244923000001", "x", Set.of(Role.GUEST));

	final UUID host = UUID.randomUUID();

	final Property hotel = Fixtures.readyHotel(host);

	final UUID id = UUID.randomUUID();

	@BeforeEach
	void setUp() {
		guest.markPhoneVerified();
		when(users.findById(guest.getId())).thenReturn(Optional.of(guest));
		when(properties.findByIdAndStatus(hotel.getId(), ListingStatus.APPROVED)).thenReturn(Optional.of(hotel));
		when(properties.findByIdAndOwnerId(hotel.getId(), host)).thenReturn(Optional.of(hotel));
		when(conversations.open(hotel.getId(), guest.getId())).thenReturn(id);
		row(guest.getId(), Side.GUEST);
		row(host, Side.HOST);
	}

	private void row(UUID me, Side side) {
		when(conversations.findMine(me, id))
			.thenReturn(Optional.of(new Row(id, hotel.getId(), "Hotel", null, side, "Outro", null, null, 0)));
	}

	private Booking booking(UUID guestId) {
		Booking booking = mock();
		when(booking.getPropertyId()).thenReturn(hotel.getId());
		when(booking.getGuestId()).thenReturn(guestId);
		when(bookings.find(id)).thenReturn(Optional.of(booking));
		return booking;
	}

	private static void refused(String code, ThrowingCallable step) {
		assertThatThrownBy(step).isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo(code));
	}

	@Test
	void guestsWithAVerifiedPhoneCanWriteAboutALiveListing() {
		var request = new OpenConversationRequest(hotel.getId(), null);
		assertThat(service.open(guest.getId(), request).conversation().mySide()).isEqualTo(Side.GUEST);
		refused("messaging.ownListing", () -> service.open(host, request));
		refused("messaging.phone.unverified", () -> service.open(UUID.randomUUID(), request));
		refused("messaging.notFound",
				() -> service.open(guest.getId(), new OpenConversationRequest(UUID.randomUUID(), null)));
	}

	@Test
	void aBookingsGuestAndOwnerShareOneConversation() {
		booking(guest.getId());
		var request = new OpenConversationRequest(null, id);
		assertThat(service.open(guest.getId(), request).conversation().id()).isEqualTo(id);
		assertThat(service.open(host, request).conversation().id()).isEqualTo(id);
		refused("messaging.notFound", () -> service.open(UUID.randomUUID(), request));
	}

	@Test
	void bookingsWrittenDownByTheOwnerHaveNobodyToChatWith() {
		booking(null);
		refused("messaging.guest.noAccount", () -> service.open(host, new OpenConversationRequest(null, id)));
		verify(conversations, never()).open(any(), any());
	}

	@Test
	void strangersCanNeitherReadNorWrite() {
		UUID stranger = UUID.randomUUID();
		refused("messaging.notFound", () -> service.get(stranger, id));
		refused("messaging.notFound", () -> service.messages(stranger, id, null, null));
		refused("messaging.notFound", () -> service.send(stranger, id, "Olá"));
		refused("messaging.notFound", () -> service.markRead(stranger, id, 1));
		verify(conversations, never()).findMessages(any(), any(), any(), any(), org.mockito.ArgumentMatchers.anyInt());
	}

	@Test
	void messagesAreTrimmedAndSentFromTheRightSide() {
		service.send(host, id, "  Bom dia\n");
		verify(conversations).add(id, host, Side.HOST, "Bom dia");
		when(conversations.findMine(host)).thenReturn(List.of());
		assertThat(service.list(host)).isEmpty();
	}

}
