package ao.kubatastay.booking;

import java.util.Set;

public enum BookingStatus {

	REQUESTED, CONFIRMED, CHECKED_IN, COMPLETED, DECLINED, EXPIRED, NO_SHOW, CANCELLED;

	/** The states that keep rooms off the calendar. A request does not: the owner may get several for one night. */
	public static final Set<BookingStatus> HOLDING_ROOMS = Set.of(CONFIRMED, CHECKED_IN);

}
