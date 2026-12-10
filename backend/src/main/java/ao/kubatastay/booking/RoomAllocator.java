package ao.kubatastay.booking;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Gives each stay room numbers so that no room is used twice on a night. The
 * numbers are internal, not the ones on the doors, so they may change whenever
 * a booking is added. Going through stays in order of arrival and taking the
 * lowest free number never needs more rooms than the busiest night does.
 */
final class RoomAllocator {

	private RoomAllocator() {
	}

	record Stay(UUID bookingId, LocalDate checkIn, LocalDate checkOut, int rooms) {

		static Stay of(Booking b) {
			return new Stay(b.getId(), b.getCheckIn(), b.getCheckOut(), b.getRooms());
		}

	}

	/** Room numbers from 1 for each booking. */
	static Map<UUID, List<Integer>> allocate(List<Stay> stays) {
		// For each room number, the day it is free again
		List<LocalDate> freeFrom = new ArrayList<>();
		Map<UUID, List<Integer>> numbers = new HashMap<>();
		for (Stay stay : stays.stream().sorted(Comparator.comparing(Stay::checkIn)).toList()) {
			List<Integer> given = new ArrayList<>();
			for (int i = 0; given.size() < stay.rooms(); i++) {
				if (i == freeFrom.size()) {
					freeFrom.add(stay.checkOut());
				}
				else if (freeFrom.get(i).isAfter(stay.checkIn())) {
					continue;
				}
				else {
					freeFrom.set(i, stay.checkOut());
				}
				given.add(i + 1);
			}
			numbers.put(stay.bookingId(), given);
		}
		return numbers;
	}

	/** How many rooms the busiest night needs. */
	static int roomsNeeded(List<Stay> stays) {
		return allocate(stays).values().stream().flatMap(List::stream).mapToInt(Integer::intValue).max().orElse(0);
	}

}
