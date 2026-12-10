package ao.kubatastay.availability;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** Tells the calendar which rooms are taken. Implemented by the booking package. */
public interface BookedRooms {

	/** Confirmed stays touching the nights from "from" to "to", both included. */
	List<Booked> find(Collection<UUID> propertyIds, LocalDate from, LocalDate to);

	/** roomTypeId is null for a home. The night of checkOut is free. */
	record Booked(UUID propertyId, UUID roomTypeId, LocalDate checkIn, LocalDate checkOut, int rooms) {

		boolean covers(LocalDate night) {
			return !night.isBefore(checkIn) && night.isBefore(checkOut);
		}

	}

}
