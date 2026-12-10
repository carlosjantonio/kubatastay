package ao.kubatastay.availability;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ao.kubatastay.availability.QuoteResponse.NightPrice;
import ao.kubatastay.availability.QuoteResponse.Reason;
import ao.kubatastay.common.web.ApiException;
import ao.kubatastay.property.ListingStatus;
import ao.kubatastay.property.Property;
import ao.kubatastay.property.PropertyRepository;

/** Prices, minimum stay and availability of each unit, and what a stay costs. */
@Service
public class CalendarService {

	static final String CURRENCY = "AOA";

	/** The most days one calendar request may read or change. */
	static final int MAX_RANGE_DAYS = 366;

	/** How far ahead owners can plan. */
	static final int MAX_DAYS_AHEAD = 730;

	static final int MAX_STAY_NIGHTS = 90;

	private final PropertyRepository properties;

	private final UnitPricingRepository pricings;

	private final CalendarDayRepository days;

	private final Clock clock;

	CalendarService(PropertyRepository properties, UnitPricingRepository pricings, CalendarDayRepository days,
			Clock clock) {
		this.properties = properties;
		this.pricings = pricings;
		this.days = days;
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
		return new CalendarResponse(CURRENCY, today(), from, to, units(property).stream()
			.map(u -> new CalendarResponse.Unit(u.roomTypeId(), u.name(), u.unitCount(),
					CalendarResponse.Pricing.from(pricingOf(u, prices)), calendar(u, prices, changes).nights(from, to)))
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
		return new PublicCalendarResponse(CURRENCY, today(), from, to, units(property).stream()
			.map(u -> new PublicCalendarResponse.Unit(u.roomTypeId(), u.name(),
					CalendarResponse.Pricing.from(pricingOf(u, prices)),
					calendar(u, prices, changes).nights(from, to)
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
		if (!checkOut.isAfter(checkIn)) {
			throw ApiException.badRequest("calendar.range.invalid", "Check-out must be after check-in");
		}
		if (checkIn.isBefore(today())) {
			throw ApiException.badRequest("calendar.past", "Check-in is in the past");
		}
		if (checkOut.isAfter(today().plusDays(MAX_DAYS_AHEAD))) {
			throw ApiException.badRequest("calendar.tooFar", "The calendar is open two years ahead");
		}
		long stay = ChronoUnit.DAYS.between(checkIn, checkOut);
		if (stay > MAX_STAY_NIGHTS) {
			throw ApiException.badRequest("calendar.stay.tooLong", "Stays can be at most " + MAX_STAY_NIGHTS + " nights");
		}
		LocalDate lastNight = checkOut.minusDays(1);
		List<UnitPricing> prices = pricings.findByPropertyId(propertyId);
		UnitPricing pricing = pricingOf(unit, prices);
		List<UnitCalendar.Night> nights = calendar(unit, prices,
				days.findByPropertyIdAndDayBetween(propertyId, checkIn, lastNight))
			.nights(checkIn, lastNight);

		int minStay = pricing == null ? 1 : pricing.getMinStay();
		long cleaningFee = pricing == null ? 0 : pricing.getCleaningFee();
		Reason reason = null;
		if (pricing == null) {
			reason = Reason.NO_PRICE;
		}
		else if (unit.capacity() != null && guests > (long) unit.capacity() * rooms) {
			reason = Reason.TOO_MANY_GUESTS;
		}
		else if (!nights.stream().allMatch(n -> n.isSellable(rooms))) {
			reason = Reason.NOT_AVAILABLE;
		}
		else if (stay < minStay) {
			reason = Reason.MIN_STAY;
		}
		Long subtotal = pricing == null ? null
				: nights.stream().mapToLong(UnitCalendar.Night::price).sum() * rooms;
		return new QuoteResponse(roomTypeId, checkIn, checkOut, rooms, guests, reason == null, reason, minStay,
				nights.stream().map(n -> new NightPrice(n.date(), n.price())).toList(), subtotal, cleaningFee,
				subtotal == null ? null : subtotal + cleaningFee, CURRENCY);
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

	private static UnitCalendar calendar(Unit unit, List<UnitPricing> prices, List<CalendarDay> changes) {
		return new UnitCalendar(pricingOf(unit, prices), unit.unitCount(),
				changes.stream().filter(c -> Objects.equals(c.getRoomTypeId(), unit.roomTypeId())).toList());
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
