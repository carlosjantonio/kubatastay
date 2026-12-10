package ao.kubatastay.booking;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** The rooms held by confirmed stays. The table refuses two stays in one room on the same night. */
@Repository
class BookedRoomRepository {

	private final JdbcClient jdbc;

	BookedRoomRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** Replaces every hold on a unit. unitId is the room type, or the property for a home. */
	void replace(UUID unitId, Collection<RoomAllocator.Stay> stays, Map<UUID, List<Integer>> numbers) {
		jdbc.sql("DELETE FROM booked_rooms WHERE unit_id = :unitId").param("unitId", unitId).update();
		for (RoomAllocator.Stay stay : stays) {
			for (int number : numbers.get(stay.bookingId())) {
				jdbc.sql("""
						INSERT INTO booked_rooms (booking_id, unit_id, unit_no, stay)
						VALUES (:bookingId, :unitId, :number, daterange(:checkIn, :checkOut))
						""")
					.param("bookingId", stay.bookingId())
					.param("unitId", unitId)
					.param("number", number)
					.param("checkIn", stay.checkIn())
					.param("checkOut", stay.checkOut())
					.update();
			}
		}
	}

	void release(UUID bookingId) {
		jdbc.sql("DELETE FROM booked_rooms WHERE booking_id = :id").param("id", bookingId).update();
	}

}
