package ao.kubatastay.booking;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ao.kubatastay.availability.CalendarService;
import ao.kubatastay.availability.QuoteResponse;
import ao.kubatastay.booking.Booking.Party;
import ao.kubatastay.booking.BookingEvent.Type;
import ao.kubatastay.common.web.ApiException;
import ao.kubatastay.property.ListingStatus;
import ao.kubatastay.property.Property;
import ao.kubatastay.property.PropertyRepository;
import ao.kubatastay.property.RoomType;
import ao.kubatastay.user.PhoneNumbers;
import ao.kubatastay.user.User;
import ao.kubatastay.user.UserRepository;

/** Requests, answers and everything that happens to a booking until check-out. */
@Service
public class BookingService {

	private static final Set<BookingStatus> OPEN = EnumSet.of(BookingStatus.REQUESTED, BookingStatus.CONFIRMED,
			BookingStatus.CHECKED_IN);

	private final BookingRepository bookings;

	private final BookedRoomRepository bookedRooms;

	private final BookingCalendar bookingCalendar;

	private final PropertyRepository properties;

	private final UserRepository users;

	private final CalendarService calendar;

	private final ApplicationEventPublisher events;

	private final Clock clock;

	private final Duration timeToAnswer;

	BookingService(BookingRepository bookings, BookedRoomRepository bookedRooms, BookingCalendar bookingCalendar,
			PropertyRepository properties, UserRepository users, CalendarService calendar,
			ApplicationEventPublisher events, Clock clock,
			@Value("${kubatastay.booking.request-expiry-hours}") int expiryHours) {
		this.bookings = bookings;
		this.bookedRooms = bookedRooms;
		this.bookingCalendar = bookingCalendar;
		this.properties = properties;
		this.users = users;
		this.calendar = calendar;
		this.events = events;
		this.clock = clock;
		this.timeToAnswer = Duration.ofHours(expiryHours);
	}

	// Guest

	@Transactional
	public BookingResponse request(UUID guestId, BookingRequest request) {
		User guest = users.findById(guestId)
			.orElseThrow(() -> ApiException.unauthorized("auth.credentials.invalid", "Unknown user"));
		if (!guest.isPhoneVerified()) {
			throw ApiException.conflict("booking.phone.unverified", "Verify your phone to make bookings");
		}
		// Also checks that the listing is live and the dates make sense
		QuoteResponse quote = calendar.quote(request.propertyId(), request.roomTypeId(), request.checkIn(),
				request.checkOut(), request.rooms(), request.guests());
		Property property = properties.findById(request.propertyId()).orElseThrow(BookingService::notFound);
		if (property.getOwnerId().equals(guestId)) {
			throw ApiException.conflict("booking.ownListing", "This is your own listing");
		}
		if (!quote.available()) {
			throw ApiException.conflict("booking.unavailable", "Not available: " + quote.reason())
				.with("reason", quote.reason());
		}
		if (!quote.total().equals(request.expectedTotal())) {
			throw ApiException.conflict("booking.priceChanged", "The price changed").with("total", quote.total());
		}
		if (bookings.guestHasBooking(guestId, property.getId(), OPEN, request.checkIn(), request.checkOut())) {
			throw ApiException.conflict("booking.duplicate", "You already have a booking here for these dates");
		}
		Instant now = clock.instant();
		Instant arrivalDayEnds = request.checkIn().plusDays(1).atStartOfDay(clock.getZone()).toInstant();
		Instant expiresAt = now.plus(timeToAnswer).isBefore(arrivalDayEnds) ? now.plus(timeToAnswer) : arrivalDayEnds;
		Booking booking = bookings.save(Booking.requested(property, guest, request, quote.total(), now, expiresAt));
		publish(booking, Type.REQUESTED);
		return response(booking, property);
	}

	@Transactional(readOnly = true)
	public List<BookingResponse> listForGuest(UUID guestId) {
		return responses(bookings.findByGuestIdOrderByCreatedAtDesc(guestId));
	}

	@Transactional(readOnly = true)
	public BookingResponse getForGuest(UUID guestId, UUID bookingId) {
		return response(bookings.findById(bookingId)
			.filter(b -> guestId.equals(b.getGuestId()))
			.orElseThrow(BookingService::notFound));
	}

	@Transactional
	public BookingResponse cancelAsGuest(UUID guestId, UUID bookingId, String reason) {
		Booking booking = bookings.findAndLock(bookingId)
			.filter(b -> guestId.equals(b.getGuestId()))
			.orElseThrow(BookingService::notFound);
		booking.cancel(Party.GUEST, reason);
		bookedRooms.release(bookingId);
		publish(booking, Type.CANCELLED_BY_GUEST);
		return response(booking);
	}

	// Owner

	@Transactional(readOnly = true)
	public List<BookingResponse> listForHost(UUID hostId) {
		return responses(bookings.findByOwner(hostId));
	}

	@Transactional
	public BookingResponse confirm(UUID hostId, UUID bookingId) {
		Booking booking = ownedAndLocked(hostId, bookingId);
		booking.confirm(clock.instant());
		if (properties.findByIdAndStatus(booking.getPropertyId(), ListingStatus.PAUSED).isPresent()) {
			throw ApiException.conflict("booking.listingPaused", "The listing is paused");
		}
		holdRooms(booking);
		publish(booking, Type.CONFIRMED);
		return response(booking);
	}

	@Transactional
	public BookingResponse decline(UUID hostId, UUID bookingId, String reason) {
		Booking booking = ownedAndLocked(hostId, bookingId);
		booking.decline(reason, clock.instant());
		publish(booking, Type.DECLINED);
		return response(booking);
	}

	@Transactional
	public BookingResponse cancelAsHost(UUID hostId, UUID bookingId, String reason) {
		Booking booking = ownedAndLocked(hostId, bookingId);
		booking.cancel(Party.HOST, reason);
		bookedRooms.release(bookingId);
		publish(booking, Type.CANCELLED_BY_HOST);
		return response(booking);
	}

	@Transactional
	public BookingResponse checkIn(UUID hostId, UUID bookingId) {
		Booking booking = ownedAndLocked(hostId, bookingId);
		booking.checkIn(today());
		return response(booking);
	}

	@Transactional
	public BookingResponse noShow(UUID hostId, UUID bookingId) {
		Booking booking = ownedAndLocked(hostId, bookingId);
		booking.noShow(today());
		bookedRooms.release(bookingId);
		return response(booking);
	}

	@Transactional
	public BookingResponse complete(UUID hostId, UUID bookingId) {
		Booking booking = ownedAndLocked(hostId, bookingId);
		booking.complete(clock.instant());
		bookedRooms.release(bookingId);
		publish(booking, Type.COMPLETED);
		return response(booking);
	}

	/** The owner's own agreement, so closed nights and the minimum stay do not stand in the way; taken rooms do. */
	@Transactional
	public BookingResponse log(UUID hostId, UUID propertyId, LoggedBookingRequest request) {
		Property property = properties.findByIdAndOwnerId(propertyId, hostId).orElseThrow(BookingService::notFound);
		QuoteResponse quote = calendar.quote(propertyId, request.roomTypeId(), request.checkIn(), request.checkOut(),
				request.rooms(), request.guests());
		if (quote.reason() == QuoteResponse.Reason.TOO_MANY_GUESTS) {
			throw ApiException.badRequest("booking.tooManyGuests", "Too many guests for these rooms");
		}
		Long total = request.total() == null ? quote.total() : request.total();
		if (total == null) {
			throw ApiException.badRequest("booking.total.required", "Give the total, because no price is set");
		}
		String phone = request.guestPhone() == null || request.guestPhone().isBlank() ? null
				: PhoneNumbers.normalize(request.guestPhone())
					.orElseThrow(() -> ApiException.badRequest("auth.phone.invalid", "Phone number is not valid"));
		Booking booking = bookings.save(Booking.logged(property, request, phone, total, clock.instant()));
		holdRooms(booking);
		publish(booking, Type.CONFIRMED);
		return response(booking, property);
	}

	// Scheduled; see BookingJobs

	/** Each in its own transaction, so one failure does not hold up the rest. */
	@Transactional
	public void expireIfLapsed(UUID bookingId) {
		Booking booking = bookings.findAndLock(bookingId).orElseThrow();
		// The owner may have answered since the job looked
		if (booking.getStatus() == BookingStatus.REQUESTED && !clock.instant().isBefore(booking.getExpiresAt())) {
			booking.expire();
			publish(booking, Type.EXPIRED);
		}
	}

	@Transactional
	public void completeIfFinished(UUID bookingId) {
		Booking booking = bookings.findAndLock(bookingId).orElseThrow();
		if (booking.getStatus() == BookingStatus.CHECKED_IN && booking.getCheckOut().isBefore(today())) {
			booking.complete(clock.instant());
			bookedRooms.release(bookingId);
			publish(booking, Type.COMPLETED);
		}
	}

	/**
	 * Takes rooms off the calendar, or fails when not enough are left. The listing
	 * is locked first, so two confirmations for the last room take turns.
	 */
	private void holdRooms(Booking booking) {
		UUID roomTypeId = booking.getRoomTypeId();
		Property property = properties.findAndLock(booking.getPropertyId()).orElseThrow(BookingService::notFound);
		// Flushed with the query, so the new booking is already among them
		List<RoomAllocator.Stay> stays = new ArrayList<>(bookingCalendar.currentStays(property.getId(), roomTypeId));
		if (stays.stream().noneMatch(s -> s.bookingId().equals(booking.getId()))) {
			stays.add(RoomAllocator.Stay.of(booking));
		}
		int unitCount = roomTypeId == null ? 1 : property.findRoomType(roomTypeId).map(RoomType::getUnitCount).orElse(0);
		if (RoomAllocator.roomsNeeded(stays) > unitCount) {
			throw ApiException.conflict("booking.noRooms", "Not enough free rooms on these dates");
		}
		bookedRooms.replace(roomTypeId == null ? property.getId() : roomTypeId, stays, RoomAllocator.allocate(stays));
	}

	private Booking ownedAndLocked(UUID hostId, UUID bookingId) {
		return bookings.findAndLock(bookingId)
			.filter(b -> properties.findByIdAndOwnerId(b.getPropertyId(), hostId).isPresent())
			.orElseThrow(BookingService::notFound);
	}

	private LocalDate today() {
		return LocalDate.now(clock);
	}

	private void publish(Booking booking, Type type) {
		events.publishEvent(new BookingEvent(booking.getId(), type));
	}

	private BookingResponse response(Booking booking) {
		return response(booking, properties.findById(booking.getPropertyId()).orElseThrow(BookingService::notFound));
	}

	private BookingResponse response(Booking booking, Property property) {
		return BookingResponse.from(booking, property, users.findById(property.getOwnerId()).orElseThrow());
	}

	private List<BookingResponse> responses(List<Booking> list) {
		Map<UUID, Property> places = byId(properties.findAllById(ids(list, Booking::getPropertyId)), Property::getId);
		Map<UUID, User> hosts = byId(users.findAllById(ids(places.values(), Property::getOwnerId)), User::getId);
		return list.stream().map(b -> {
			Property p = places.get(b.getPropertyId());
			return BookingResponse.from(b, p, hosts.get(p.getOwnerId()));
		}).toList();
	}

	private static <T> Set<UUID> ids(java.util.Collection<T> items, Function<T, UUID> id) {
		return items.stream().map(id).filter(Objects::nonNull).collect(Collectors.toSet());
	}

	private static <T> Map<UUID, T> byId(List<T> items, Function<T, UUID> id) {
		return items.stream().collect(Collectors.toMap(id, Function.identity()));
	}

	private static ApiException notFound() {
		return new ApiException(HttpStatus.NOT_FOUND, "booking.notFound", "Booking not found");
	}

}
