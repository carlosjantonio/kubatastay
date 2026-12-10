package ao.kubatastay.booking;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface BookingRepository extends JpaRepository<Booking, UUID> {

	/** So that two people changing one booking at once take turns. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select b from Booking b where b.id = :id")
	Optional<Booking> findAndLock(UUID id);

	List<Booking> findByGuestIdOrderByCreatedAtDesc(UUID guestId);

	@Query("""
			select b from Booking b where b.propertyId in (select p.id from Property p where p.ownerId = :ownerId)
			order by b.checkIn, b.createdAt
			""")
	List<Booking> findByOwner(UUID ownerId);

	boolean existsByRoomTypeId(UUID roomTypeId);

	/** Stays holding rooms on any night from "from" until the day before "until". */
	@Query("""
			select b from Booking b
			where b.propertyId in :propertyIds and b.status in :statuses and b.checkIn < :until and b.checkOut > :from
			""")
	List<Booking> findOverlapping(Collection<UUID> propertyIds, Collection<BookingStatus> statuses, LocalDate from,
			LocalDate until);

	@Query("""
			select count(b) > 0 from Booking b
			where b.guestId = :guestId and b.propertyId = :propertyId and b.status in :statuses
			  and b.checkIn < :checkOut and b.checkOut > :checkIn
			""")
	boolean guestHasBooking(UUID guestId, UUID propertyId, Collection<BookingStatus> statuses, LocalDate checkIn,
			LocalDate checkOut);

	@Query("select b.id from Booking b where b.status = BookingStatus.REQUESTED and b.expiresAt <= :now order by b.expiresAt")
	List<UUID> findLapsedRequests(Instant now, Limit limit);

	@Query("select b.id from Booking b where b.status = BookingStatus.CHECKED_IN and b.checkOut < :today")
	List<UUID> findFinishedStays(LocalDate today, Limit limit);

}
