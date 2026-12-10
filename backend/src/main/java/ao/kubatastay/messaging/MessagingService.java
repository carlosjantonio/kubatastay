package ao.kubatastay.messaging;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ao.kubatastay.booking.Booking;
import ao.kubatastay.booking.BookingLookup;
import ao.kubatastay.common.web.ApiException;
import ao.kubatastay.messaging.ConversationRepository.Row;
import ao.kubatastay.messaging.ConversationResponse.Details;
import ao.kubatastay.messaging.ConversationResponse.Message;
import ao.kubatastay.property.ListingStatus;
import ao.kubatastay.property.Property;
import ao.kubatastay.property.PropertyRepository;
import ao.kubatastay.user.User;
import ao.kubatastay.user.UserRepository;

/** Chat between a guest and a listing's owner. Anyone else is told the conversation does not exist. */
@Service
public class MessagingService {

	static final int PAGE = 50;

	private final ConversationRepository conversations;

	private final PropertyRepository properties;

	private final BookingLookup bookings;

	private final UserRepository users;

	MessagingService(ConversationRepository conversations, PropertyRepository properties, BookingLookup bookings,
			UserRepository users) {
		this.conversations = conversations;
		this.properties = properties;
		this.bookings = bookings;
		this.users = users;
	}

	/** Finds or makes the conversation. Nobody sees it in their list before the first message. */
	@Transactional
	public Details open(UUID me, OpenConversationRequest request) {
		UUID propertyId;
		UUID guestId;
		if (request.bookingId() != null) {
			Booking booking = bookings.find(request.bookingId()).orElseThrow(MessagingService::notFound);
			boolean mine = me.equals(booking.getGuestId())
					|| properties.findByIdAndOwnerId(booking.getPropertyId(), me).isPresent();
			if (!mine) {
				throw notFound();
			}
			if (booking.getGuestId() == null) {
				throw ApiException.conflict("messaging.guest.noAccount", "This guest has no account to write to");
			}
			propertyId = booking.getPropertyId();
			guestId = booking.getGuestId();
		}
		else {
			Property property = properties.findByIdAndStatus(request.propertyId(), ListingStatus.APPROVED)
				.orElseThrow(MessagingService::notFound);
			if (property.getOwnerId().equals(me)) {
				throw ApiException.conflict("messaging.ownListing", "This is your own listing");
			}
			if (!users.findById(me).map(User::isPhoneVerified).orElse(false)) {
				throw ApiException.conflict("messaging.phone.unverified", "Verify your phone to send messages");
			}
			propertyId = property.getId();
			guestId = me;
		}
		return get(me, conversations.open(propertyId, guestId));
	}

	@Transactional(readOnly = true)
	public List<ConversationResponse> list(UUID me) {
		return conversations.findMine(me).stream().map(MessagingService::response).toList();
	}

	@Transactional(readOnly = true)
	public int countUnread(UUID me) {
		return conversations.countUnread(me);
	}

	@Transactional(readOnly = true)
	public Details get(UUID me, UUID conversationId) {
		return new Details(response(mine(me, conversationId)), conversations.findBookings(conversationId));
	}

	@Transactional(readOnly = true)
	public List<Message> messages(UUID me, UUID conversationId, Long after, Long before) {
		mine(me, conversationId);
		return conversations.findMessages(conversationId, me, after, before, PAGE);
	}

	@Transactional
	public Message send(UUID me, UUID conversationId, String text) {
		return conversations.add(conversationId, me, mine(me, conversationId).mySide(), text.strip());
	}

	@Transactional
	public void markRead(UUID me, UUID conversationId, long upTo) {
		conversations.markRead(conversationId, mine(me, conversationId).mySide(), upTo);
	}

	private Row mine(UUID me, UUID conversationId) {
		return conversations.findMine(me, conversationId).orElseThrow(MessagingService::notFound);
	}

	private static ConversationResponse response(Row r) {
		return new ConversationResponse(r.id(), r.propertyId(), r.propertyTitle(),
				r.photoId() == null ? null : "/api/v1/public/photos/" + r.photoId(), r.mySide(), r.otherName(),
				r.lastMessage(), r.lastMessageAt(), r.unread());
	}

	private static ApiException notFound() {
		return new ApiException(HttpStatus.NOT_FOUND, "messaging.notFound", "Conversation not found");
	}

}
