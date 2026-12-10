package ao.kubatastay.availability;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.BinaryOperator;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ao.kubatastay.availability.BookedRooms.Booked;
import ao.kubatastay.availability.QuoteResponse.NightPrice;
import ao.kubatastay.availability.QuoteResponse.Reason;
import ao.kubatastay.common.web.ApiException;
import ao.kubatastay.property.ListingStatus;
import ao.kubatastay.property.Property;
import ao.kubatastay.property.PropertyRepository;

/** Prices, minimum stay and availability of each unit, and what a stay costs. */
@Service
public class CalendarService {

	public static final String CURRENCY = "AOA";

	/** The most days one calendar request may read or change. */
	static final int MAX_RANGE_DAYS = 366;

	/** How far ahead owners can plan. */
	static final int MAX_DAYS_AHEAD = 730;

	static final int MAX_STAY_NIGHTS = 90;

	private final PropertyRepository properties;

	private final UnitPricingRepository pricings;

	private final CalendarDayRepository days;

	private final BookedRooms bookedRooms;

	private final Clock clock;

	CalendarService(PropertyRepository properties, UnitPricingRepository pricings, CalendarDayRepository days,
			BookedRooms bookedRooms, Clock clock) {
		this.properties = properties;
		this.pricings = pricings;
		this.days = days;
		this.bookedRooms = bookedRooms;
		this.clock = clock;
	}

	/** What can be booked: a room type, or the whole home when roomTypeId is null. */
	private record Unit(UUID roomTypeId, String name, int unitCount, Integer capacity) {
	}

	// Owner

	@Transactional(readOnly = true)
	public CalendarResponse getMine(UUID ownerId, UUID propertyId, LocalDate from, LocalDate to) {
		Property property = owned(ownerId, propertyId);
		requireRange(from, to);
		List<UnitPricing> prices = pricings.findByPropertyId(propertyId);
		List<CalendarDay> changes = days.findByPropertyIdAndDayBetween(propertyId, from, to);
		List<Booked> booked = bookedRooms.find(List.of(propertyId), from, to);
		return new CalendarResponse(CURRENCY, today(), from, to, units(property).stream()
			.map(u -> new CalendarResponse.Unit(u.roomTypeId(), u.name(), u.unitCount(),
					CalendarResponse.Pricing.from(pricingOf(u, prices)),
					calendar(u, prices, changes, booked).nights(from, to)))
			.toList());
	}

	@Transactional
	public CalendarResponse.Pricing savePricing(UUID ownerId, UUID propertyId, PricingRequest request) {
		Unit unit = unit(owned(ownerId, propertyId), request.roomTypeId());
		UnitPricing pricing = pricingOf(unit, pricings.findByPropertyId(propertyId));
		if (pricing == null) {
			pricing = pricings.save(new UnitPricing(propertyId, unit.roomTypeId(), request));
		}
		else {
			pricing.update(request);
		}
		return CalendarResponse.Pricing.from(pricing);
	}

	@Transactional
	public void change(UUID ownerId, UUID propertyId, CalendarChangeRequest request) {
		Unit unit = unit(owned(ownerId, propertyId), request.roomTypeId());
		LocalDate from = request.from();
		LocalDate to = request.to();
		requireRange(from, to);
		if (from.isBefore(today())) {
			throw ApiException.badRequest("calendar.past", "Nights in the past cannot be changed");
		}
		if (to.isAfter(today().plusDays(MAX_DAYS_AHEAD))) {
			throw ApiException.badRequest("calendar.tooFar", "The calendar is open two years ahead");
		}
		switch (request.action()) {
			case SET_PRICE -> {
				if (pricingOf(unit, pricings.findByPropertyId(propertyId)) == null) {
					throw ApiException.badRequest("calendar.pricing.required", "Set the normal price first");
				}
				days.setPrice(propertyId, unit.roomTypeId(), from, to, request.price());
			}
			case SET_AVAILABILITY -> {
				if (request.availableUnits() > unit.unitCount()) {
					throw ApiException.badRequest("calendar.units.tooMany", "There are only " + unit.unitCount());
				}
				days.setAvailableUnits(propertyId, unit.roomTypeId(), from, to, request.availableUnits());
			}
			case RESET -> days.reset(propertyId, unit.roomTypeId(), from, to);
		}
	}

	// Public

	@Transactional(readOnly = true)
	public PublicCalendarResponse getPublic(UUID propertyId, LocalDate from, LocalDate to) {
		Property property = live(propertyId);
		requireRange(from, to);
		List<UnitPricing> prices = pricings.findByPropertyId(propertyId);
		List<CalendarDay> changes = days.findByPropertyIdAndDayBetween(propertyId, from, to);
		List<Booked> booked = bookedRooms.find(List.of(propertyId), from, to);
		return new PublicCalendarResponse(CURRENCY, today(), from, to, units(property).stream()
			.map(u -> new PublicCalendarResponse.Unit(u.roomTypeId(), u.name(),
					CalendarResponse.Pricing.from(pricingOf(u, prices)),
					calendar(u, prices, changes, booked).nights(from, to)
						.stream()
						.map(PublicCalendarResponse.Night::from)
						.toList()))
			.toList());
	}

	/** The night of check-out is not paid. The cleaning fee is charged once per stay. */
	@Transactional(readOnly = true)
	public QuoteResponse quote(UUID propertyId, UUID roomTypeId, LocalDate checkIn, LocalDate checkOut, int rooms,
			int guests) {
		Unit unit = unit(live(propertyId), roomTypeId);
		requireStay(checkIn, checkOut);
		LocalDate lastNight = checkOut.minusDays(1);
		List<UnitPricing> prices = pricings.findByPropertyId(propertyId);
		UnitPricing pricing = pricingOf(unit, prices);
		Stay stay = stay(unit, pricing, calendar(unit, prices,
				days.findByPropertyIdAndDayBetween(propertyId, checkIn, lastNight),
				bookedRooms.find(List.of(propertyId), checkIn, lastNight))
			.nights(checkIn, lastNight), rooms, guests);
		return new QuoteResponse(roomTypeId, checkIn, checkOut, rooms, guests, stay.reason() == null, stay.reason(),
				pricing == null ? 1 : pricing.getMinStay(),
				stay.nights().stream().map(n -> new NightPrice(n.date(), n.price())).toList(), stay.subtotal(),
				pricing == null ? 0 : pricing.getCleaningFee(), stay.total(), CURRENCY);
	}

	// Search

	/** A unit search is considering. roomTypeId is null for a home. */
	public record Candidate(UUID propertyId, UUID roomTypeId, int unitCount, Integer capacity) {
	}

	/**
	 * What search shows for a listing: how many rooms the guests need and their
	 * price per night together. total is null without dates, and both prices are
	 * null when the owner has set none.
	 */
	public record Offer(UUID roomTypeId, int rooms, Long nightlyPrice, Long total) {
	}

	/** Dates are both null (show normal prices) or both set. Prices are per night for all rooms needed. */
	public record OfferFilter(LocalDate checkIn, LocalDate checkOut, int guests, Long minPrice, Long maxPrice) {

		private boolean acceptsPrice(Long price) {
			if (price == null) {
				return checkIn == null && minPrice == null && maxPrice == null;
			}
			return (minPrice == null || price >= minPrice) && (maxPrice == null || price <= maxPrice);
		}

	}

	/** The cheapest unit of each listing that fits; listings where nothing fits are left out. */
	@Transactional(readOnly = true)
	public Map<UUID, Offer> cheapestOffers(List<Candidate> candidates, OfferFilter filter) {
		LocalDate checkIn = filter.checkIn();
		LocalDate checkOut = filter.checkOut();
		if ((checkIn == null) != (checkOut == null)) {
			throw ApiException.badRequest("calendar.dates.incomplete", "Give both check-in and check-out, or neither");
		}
		if (checkIn != null) {
			requireStay(checkIn, checkOut);
		}
		Set<UUID> ids = candidates.stream().map(Candidate::propertyId).collect(Collectors.toSet());
		if (ids.isEmpty()) {
			return Map.of();
		}
		Map<UUID, List<UnitPricing>> prices = pricings.findByPropertyIdIn(ids)
			.stream()
			.collect(Collectors.groupingBy(UnitPricing::getPropertyId));
		Map<UUID, List<CalendarDay>> changes = checkIn == null ? Map.of()
				: days.findByPropertyIdInAndDayBetween(ids, checkIn, checkOut.minusDays(1))
					.stream()
					.collect(Collectors.groupingBy(CalendarDay::getPropertyId));
		Map<UUID, List<Booked>> booked = checkIn == null ? Map.of()
				: bookedRooms.find(ids, checkIn, checkOut.minusDays(1))
					.stream()
					.collect(Collectors.groupingBy(Booked::propertyId));

		Map<UUID, Offer> cheapest = new HashMap<>();
		for (Candidate c : candidates) {
			Offer offer = offer(c, prices.getOrDefault(c.propertyId(), List.of()),
					changes.getOrDefault(c.propertyId(), List.of()), booked.getOrDefault(c.propertyId(), List.of()),
					filter);
			if (offer != null) {
				cheapest.merge(c.propertyId(), offer, BinaryOperator.minBy(
						Comparator.comparing(Offer::nightlyPrice, Comparator.nullsLast(Comparator.naturalOrder()))));
			}
		}
		return cheapest;
	}

	/** null when the unit does not fit the search. */
	private Offer offer(Candidate c, List<UnitPricing> prices, List<CalendarDay> changes, List<Booked> booked,
			OfferFilter filter) {
		int rooms = c.capacity() == null ? 1 : Math.ceilDiv(filter.guests(), c.capacity());
		if (rooms > c.unitCount()) {
			return null;
		}
		Unit unit = new Unit(c.roomTypeId(), null, c.unitCount(), c.capacity());
		UnitPricing pricing = pricingOf(unit, prices);
		Long nightly = null;
		Long total = null;
		if (filter.checkIn() != null) {
			LocalDate lastNight = filter.checkOut().minusDays(1);
			Stay stay = stay(unit, pricing, calendar(unit, prices, changes, booked).nights(filter.checkIn(), lastNight), rooms,
					filter.guests());
			if (stay.reason() != null) {
				return null;
			}
			nightly = stay.subtotal() / stay.nights().size();
			total = stay.total();
		}
		else if (pricing != null) {
			nightly = pricing.lowestPrice() * rooms;
		}
		return filter.acceptsPrice(nightly) ? new Offer(c.roomTypeId(), rooms, nightly, total) : null;
	}

	/** reason is null when the stay can be booked. The prices are null when the unit has none. */
	private record Stay(Reason reason, List<UnitCalendar.Night> nights, Long subtotal, Long total) {
	}

	private static Stay stay(Unit unit, UnitPricing pricing, List<UnitCalendar.Night> nights, int rooms, int guests) {
		if (pricing == null) {
			return new Stay(Reason.NO_PRICE, nights, null, null);
		}
		Reason reason = null;
		if (unit.capacity() != null && guests > (long) unit.capacity() * rooms) {
			reason = Reason.TOO_MANY_GUESTS;
		}
		else if (!nights.stream().allMatch(n -> n.isSellable(rooms))) {
			reason = Reason.NOT_AVAILABLE;
		}
		else if (nights.size() < pricing.getMinStay()) {
			reason = Reason.MIN_STAY;
		}
		long subtotal = nights.stream().mapToLong(UnitCalendar.Night::price).sum() * rooms;
		return new Stay(reason, nights, subtotal, subtotal + pricing.getCleaningFee());
	}

	private void requireStay(LocalDate checkIn, LocalDate checkOut) {
		if (!checkOut.isAfter(checkIn)) {
			throw ApiException.badRequest("calendar.range.invalid", "Check-out must be after check-in");
		}
		if (checkIn.isBefore(today())) {
			throw ApiException.badRequest("calendar.past", "Check-in is in the past");
		}
		if (checkOut.isAfter(today().plusDays(MAX_DAYS_AHEAD))) {
			throw ApiException.badRequest("calendar.tooFar", "The calendar is open two years ahead");
		}
		if (ChronoUnit.DAYS.between(checkIn, checkOut) > MAX_STAY_NIGHTS) {
			throw ApiException.badRequest("calendar.stay.tooLong", "Stays can be at most " + MAX_STAY_NIGHTS + " nights");
		}
	}

	private LocalDate today() {
		return LocalDate.now(clock);
	}

	private static void requireRange(LocalDate from, LocalDate to) {
		if (to.isBefore(from)) {
			throw ApiException.badRequest("calendar.range.invalid", "The end date is before the start date");
		}
		if (ChronoUnit.DAYS.between(from, to) >= MAX_RANGE_DAYS) {
			throw ApiException.badRequest("calendar.range.tooLong", "Choose at most one year at a time");
		}
	}

	private static List<Unit> units(Property p) {
		return p.getType().sellsRooms()
				? p.getRoomTypes()
					.stream()
					.map(r -> new Unit(r.getId(), r.getName(), r.getUnitCount(), r.getCapacity()))
					.toList()
				: List.of(new Unit(null, p.getTitle(), 1, p.getMaxGuests()));
	}

	private static Unit unit(Property property, UUID roomTypeId) {
		return units(property).stream()
			.filter(u -> Objects.equals(u.roomTypeId(), roomTypeId))
			.findFirst()
			.orElseThrow(() -> ApiException.badRequest("calendar.unit.invalid", "Choose one of this listing's room types"));
	}

	private static UnitPricing pricingOf(Unit unit, List<UnitPricing> prices) {
		return prices.stream()
			.filter(p -> Objects.equals(p.getRoomTypeId(), unit.roomTypeId()))
			.findFirst()
			.orElse(null);
	}

	private static UnitCalendar calendar(Unit unit, List<UnitPricing> prices, List<CalendarDay> changes,
			List<Booked> booked) {
		return new UnitCalendar(pricingOf(unit, prices), unit.unitCount(),
				changes.stream().filter(c -> Objects.equals(c.getRoomTypeId(), unit.roomTypeId())).toList(),
				booked.stream().filter(b -> Objects.equals(b.roomTypeId(), unit.roomTypeId())).toList());
	}

	private Property owned(UUID ownerId, UUID propertyId) {
		return properties.findByIdAndOwnerId(propertyId, ownerId).orElseThrow(CalendarService::notFound);
	}

	private Property live(UUID propertyId) {
		return properties.findByIdAndStatus(propertyId, ListingStatus.APPROVED).orElseThrow(CalendarService::notFound);
	}

	private static ApiException notFound() {
		return new ApiException(HttpStatus.NOT_FOUND, "property.notFound", "Listing not found");
	}

}
