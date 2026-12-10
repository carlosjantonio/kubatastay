package ao.kubatastay.availability;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/** Range changes are single statements, so two people editing at once cannot create a night twice. */
interface CalendarDayRepository extends JpaRepository<CalendarDay, UUID> {

	List<CalendarDay> findByPropertyIdAndDayBetween(UUID propertyId, LocalDate from, LocalDate to);

	List<CalendarDay> findByPropertyIdInAndDayBetween(Collection<UUID> propertyIds, LocalDate from, LocalDate to);

	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query(nativeQuery = true, value = """
			INSERT INTO calendar_days (id, property_id, room_type_id, day, price)
			SELECT gen_random_uuid(), CAST(:propertyId AS uuid), CAST(:roomTypeId AS uuid), CAST(d AS date), :price
			FROM generate_series(CAST(:from AS timestamp), CAST(:to AS timestamp), INTERVAL '1 day') AS d
			ON CONFLICT ON CONSTRAINT calendar_days_unit_day_key DO UPDATE SET price = EXCLUDED.price
			""")
	void setPrice(UUID propertyId, UUID roomTypeId, LocalDate from, LocalDate to, long price);

	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query(nativeQuery = true, value = """
			INSERT INTO calendar_days (id, property_id, room_type_id, day, available_units)
			SELECT gen_random_uuid(), CAST(:propertyId AS uuid), CAST(:roomTypeId AS uuid), CAST(d AS date), :units
			FROM generate_series(CAST(:from AS timestamp), CAST(:to AS timestamp), INTERVAL '1 day') AS d
			ON CONFLICT ON CONSTRAINT calendar_days_unit_day_key DO UPDATE SET available_units = EXCLUDED.available_units
			""")
	void setAvailableUnits(UUID propertyId, UUID roomTypeId, LocalDate from, LocalDate to, int units);

	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query(nativeQuery = true, value = """
			DELETE FROM calendar_days
			WHERE property_id = :propertyId AND room_type_id IS NOT DISTINCT FROM CAST(:roomTypeId AS uuid)
			  AND day BETWEEN :from AND :to
			""")
	void reset(UUID propertyId, UUID roomTypeId, LocalDate from, LocalDate to);

}
