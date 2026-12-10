package ao.kubatastay.booking;

import java.util.UUID;

/** Something guest or owner should hear about by email. */
record BookingEvent(UUID bookingId, Type type) {

	enum Type {

		REQUESTED, CONFIRMED, DECLINED, EXPIRED, CANCELLED_BY_GUEST, CANCELLED_BY_HOST, COMPLETED

	}

}
