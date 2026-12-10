package ao.kubatastay.messaging;

import java.util.UUID;

import jakarta.validation.constraints.AssertTrue;

/** About a live listing (guests only) or about a booking (its guest or its owner). Exactly one of the two. */
public record OpenConversationRequest(UUID propertyId, UUID bookingId) {

	@AssertTrue(message = "Give propertyId or bookingId")
	boolean isOneSubject() {
		return (propertyId == null) != (bookingId == null);
	}

}
