package ao.kubatastay.booking;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import ao.kubatastay.booking.RoomAllocator.Stay;

/** Plain logic, no database. */
class RoomAllocatorTests {

	static final LocalDate DAY = LocalDate.of(2027, 1, 4);

	private static Stay stay(int from, int to, int rooms) {
		return new Stay(UUID.randomUUID(), DAY.plusDays(from), DAY.plusDays(to), rooms);
	}

	@Test
	void aRoomIsFreeAgainOnTheDayOfCheckOut() {
		assertThat(RoomAllocator.roomsNeeded(List.of(stay(0, 2, 1), stay(2, 4, 1)))).isEqualTo(1);
		assertThat(RoomAllocator.roomsNeeded(List.of(stay(0, 3, 1), stay(2, 4, 1)))).isEqualTo(2);
		assertThat(RoomAllocator.roomsNeeded(List.of())).isZero();
	}

	@Test
	void neverSharesARoomAndNeverNeedsMoreThanTheBusiestNight() {
		Random random = new Random(7);
		for (int round = 0; round < 300; round++) {
			List<Stay> stays = new ArrayList<>();
			Map<Integer, Integer> perNight = new HashMap<>();
			for (int i = 0; i < 12; i++) {
				int from = random.nextInt(20);
				Stay s = stay(from, from + 1 + random.nextInt(6), 1 + random.nextInt(3));
				stays.add(s);
				for (int night = from; DAY.plusDays(night).isBefore(s.checkOut()); night++) {
					perNight.merge(night, s.rooms(), Integer::sum);
				}
			}
			int busiest = perNight.values().stream().mapToInt(Integer::intValue).max().orElseThrow();
			assertThat(RoomAllocator.roomsNeeded(stays)).isEqualTo(busiest);

			Map<UUID, List<Integer>> numbers = RoomAllocator.allocate(stays);
			for (Stay a : stays) {
				assertThat(numbers.get(a.bookingId())).hasSize(a.rooms()).doesNotHaveDuplicates();
				for (Stay b : stays) {
					if (a != b && a.checkIn().isBefore(b.checkOut()) && b.checkIn().isBefore(a.checkOut())) {
						assertThat(numbers.get(a.bookingId())).doesNotContainAnyElementsOf(numbers.get(b.bookingId()));
					}
				}
			}
		}
	}

}
