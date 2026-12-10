package ao.kubatastay.availability;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import ao.kubatastay.availability.CalendarChangeRequest.Action;
import ao.kubatastay.availability.CalendarService.Candidate;
import ao.kubatastay.availability.CalendarService.Offer;
import ao.kubatastay.availability.CalendarService.OfferFilter;
import ao.kubatastay.availability.QuoteResponse.Reason;
import ao.kubatastay.common.web.ApiException;
import ao.kubatastay.property.Fixtures;
import ao.kubatastay.property.ListingStatus;
import ao.kubatastay.property.Property;
import ao.kubatastay.property.PropertyRepository;

/** Calendar rules with mocked repositories and a fixed date. No database. */
class CalendarServiceTests {

	/** 23:30 UTC on Wednesday 6 January is already Thursday the 7th in Luanda. */
	static final Clock CLOCK = Clock.fixed(Instant.parse("2027-01-06T23:30:00Z"), ZoneId.of("Africa/Luanda"));

	static final LocalDate TODAY = LocalDate.of(2027, 1, 7);

	final UUID owner = UUID.randomUUID();

	final Property hotel = Fixtures.readyHotel(owner);

	final UUID room = hotel.getRoomTypes().getFirst().getId();

	final PropertyRepository properties = mock();

	final UnitPricingRepository pricings = mock();

	final CalendarDayRepository days = mock();

	final BookedRooms bookedRooms = mock();

	final CalendarService service = new CalendarService(properties, pricings, days, bookedRooms, CLOCK);

	@BeforeEach
	void listing() {
		use(hotel);
		when(pricings.save(any())).thenAnswer(i -> i.getArgument(0));
		price(hotel, room, new PricingRequest(room, 40_000L, 55_000L, 2, 5_000L));
	}

	private void use(Property p) {
		when(properties.findByIdAndOwnerId(p.getId(), owner)).thenReturn(Optional.of(p));
		when(properties.findByIdAndStatus(p.getId(), ListingStatus.APPROVED)).thenReturn(Optional.of(p));
	}

	private void price(Property p, UUID roomTypeId, PricingRequest request) {
		when(pricings.findByPropertyId(p.getId())).thenReturn(List.of(new UnitPricing(p.getId(), roomTypeId, request)));
	}

	private void changed(CalendarDay... changes) {
		when(days.findByPropertyIdAndDayBetween(any(), any(), any())).thenReturn(List.of(changes));
	}

	private QuoteResponse quote(int nights, int rooms, int guests) {
		return service.quote(hotel.getId(), room, TODAY, TODAY.plusDays(nights), rooms, guests);
	}

	private static void assertCode(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, String code) {
		assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getCode()).isEqualTo(code));
	}

	@Test
	void quoteAddsUpNightsRoomsAndOneCleaningFee() {
		// Thursday, Friday and Saturday nights
		QuoteResponse q = quote(3, 2, 4);
		assertThat(q.available()).isTrue();
		assertThat(q.nights()).hasSize(3);
		assertThat(q.subtotal()).isEqualTo((40_000 + 55_000 + 55_000) * 2);
		assertThat(q.total()).isEqualTo(305_000);
		assertThat(q.currency()).isEqualTo("AOA");
	}

	@Test
	void quoteSaysWhyAStayCannotBeBooked() {
		assertThat(quote(1, 1, 1).reason()).isEqualTo(Reason.MIN_STAY);
		assertThat(quote(2, 1, 3).reason()).isEqualTo(Reason.TOO_MANY_GUESTS);
		assertThat(quote(2, 5, 5).reason()).isEqualTo(Reason.NOT_AVAILABLE);
		changed(new CalendarDay(hotel.getId(), room, TODAY.plusDays(1), null, 0));
		assertThat(quote(2, 1, 2).reason()).isEqualTo(Reason.NOT_AVAILABLE);
		when(pricings.findByPropertyId(hotel.getId())).thenReturn(List.of());
		QuoteResponse q = quote(2, 1, 2);
		assertThat(q.reason()).isEqualTo(Reason.NO_PRICE);
		assertThat(q.total()).isNull();
	}

	@Test
	void theNightOfCheckOutIsNotAskedFor() {
		quote(2, 1, 1);
		verify(days).findByPropertyIdAndDayBetween(hotel.getId(), TODAY, TODAY.plusDays(1));
	}

	@Test
	void quoteRejectsBadDates() {
		assertCode(() -> quote(0, 1, 1), "calendar.range.invalid");
		assertCode(() -> quote(91, 1, 1), "calendar.stay.tooLong");
		assertCode(() -> service.quote(hotel.getId(), room, TODAY.minusDays(1), TODAY.plusDays(1), 1, 1), "calendar.past");
		assertCode(() -> service.quote(hotel.getId(), room, TODAY.plusDays(730), TODAY.plusDays(731), 1, 1),
				"calendar.tooFar");
	}

	@Test
	void aHotelNeedsARoomTypeAndAHomeHasNone() {
		assertCode(() -> service.quote(hotel.getId(), null, TODAY, TODAY.plusDays(2), 1, 1), "calendar.unit.invalid");

		Property home = new Property(owner, Fixtures.home(6));
		use(home);
		price(home, null, new PricingRequest(null, 80_000L, null, 1, 10_000L));
		assertThat(service.quote(home.getId(), null, TODAY, TODAY.plusDays(2), 1, 6).total()).isEqualTo(170_000);
		assertThat(service.quote(home.getId(), null, TODAY, TODAY.plusDays(2), 1, 7).reason())
			.isEqualTo(Reason.TOO_MANY_GUESTS);
		assertCode(() -> service.savePricing(owner, home.getId(), new PricingRequest(room, 1L, null, null, null)),
				"calendar.unit.invalid");
	}

	@Test
	void pricingIsCreatedOnceThenUpdated() {
		service.savePricing(owner, hotel.getId(), new PricingRequest(room, 60_000L, null, null, null));
		verify(pricings, never()).save(any());

		when(pricings.findByPropertyId(hotel.getId())).thenReturn(List.of());
		var saved = service.savePricing(owner, hotel.getId(), new PricingRequest(room, 60_000L, null, null, null));
		verify(pricings).save(any());
		assertThat(saved).isEqualTo(new CalendarResponse.Pricing(60_000, null, 1, 0));
	}

	@Test
	void changesAreCheckedBeforeTheyReachTheDatabase() {
		UUID id = hotel.getId();
		assertCode(() -> service.change(owner, id,
				new CalendarChangeRequest(room, TODAY.minusDays(1), TODAY, Action.RESET, null, null)), "calendar.past");
		assertCode(() -> service.change(owner, id,
				new CalendarChangeRequest(room, TODAY, TODAY.minusDays(1), Action.RESET, null, null)), "calendar.range.invalid");
		assertCode(() -> service.change(owner, id,
				new CalendarChangeRequest(room, TODAY, TODAY.plusDays(366), Action.RESET, null, null)), "calendar.range.tooLong");
		assertCode(() -> service.change(owner, id,
				new CalendarChangeRequest(room, TODAY, TODAY, Action.SET_AVAILABILITY, null, 5)), "calendar.units.tooMany");
		when(pricings.findByPropertyId(id)).thenReturn(List.of());
		assertCode(() -> service.change(owner, id,
				new CalendarChangeRequest(room, TODAY, TODAY, Action.SET_PRICE, 70_000L, null)), "calendar.pricing.required");
		verify(days, never()).setPrice(any(), any(), any(), any(), anyLong());
		verify(days, never()).setAvailableUnits(any(), any(), any(), any(), anyInt());
		verify(days, never()).reset(any(), any(), any(), any());
	}

	@Test
	void someoneElsesListingLooksMissing() {
		assertCode(() -> service.getMine(UUID.randomUUID(), hotel.getId(), TODAY, TODAY), "property.notFound");
		assertCode(() -> service.getPublic(UUID.randomUUID(), TODAY, TODAY), "property.notFound");
	}

	@Test
	void ownersSeeRoomCountsAndGuestsOnlySeeFreeOrNot() {
		changed(new CalendarDay(hotel.getId(), room, TODAY, null, 1), new CalendarDay(hotel.getId(), room, TODAY.plusDays(1), null, 0));
		var mine = service.getMine(owner, hotel.getId(), TODAY, TODAY.plusDays(2)).units().getFirst();
		assertThat(mine.nights()).extracting(UnitCalendar.Night::availableUnits).containsExactly(1, 0, 4);
		var seen = service.getPublic(hotel.getId(), TODAY, TODAY.plusDays(2));
		assertThat(seen.today()).isEqualTo(TODAY);
		assertThat(seen.units().getFirst().nights()).extracting(PublicCalendarResponse.Night::available)
			.containsExactly(true, false, true);
	}

	@Test
	void searchOffersTheCheapestUnitThatFits() {
		UUID id = hotel.getId();
		UUID suite = UUID.randomUUID();
		var candidates = List.of(new Candidate(id, room, 4, 2), new Candidate(id, suite, 1, 3));
		when(pricings.findByPropertyIdIn(any())).thenReturn(
				List.of(new UnitPricing(id, room, new PricingRequest(room, 40_000L, 55_000L, 2, 5_000L)),
						new UnitPricing(id, suite, new PricingRequest(suite, 70_000L, null, 1, 0L))));

		// No dates: the normal price, and as many rooms as the guests need
		assertThat(service.cheapestOffers(candidates, new OfferFilter(null, null, 1, null, null)))
			.containsEntry(id, new Offer(room, 1, 40_000L, null));
		assertThat(service.cheapestOffers(candidates, new OfferFilter(null, null, 3, null, null)))
			.containsEntry(id, new Offer(suite, 1, 70_000L, null));
		assertThat(service.cheapestOffers(candidates, new OfferFilter(null, null, 9, null, null))).isEmpty();
		// The double is too cheap for this price range, the suite is not
		assertThat(service.cheapestOffers(candidates, new OfferFilter(null, null, 1, 60_000L, 80_000L)))
			.containsEntry(id, new Offer(suite, 1, 70_000L, null));
		// One night is too short for the double; two nights cost 40 000 + 55 000 + 5 000
		assertThat(service.cheapestOffers(candidates, new OfferFilter(TODAY, TODAY.plusDays(1), 1, null, null)))
			.containsEntry(id, new Offer(suite, 1, 70_000L, 70_000L));
		assertThat(service.cheapestOffers(candidates, new OfferFilter(TODAY, TODAY.plusDays(2), 1, null, null)))
			.containsEntry(id, new Offer(room, 1, 47_500L, 100_000L));
	}

	@Test
	void searchNeedsBothDatesOrNeither() {
		assertCode(() -> service.cheapestOffers(List.of(), new OfferFilter(TODAY, null, 1, null, null)),
				"calendar.dates.incomplete");
		assertCode(() -> service.cheapestOffers(List.of(), new OfferFilter(TODAY.minusDays(1), TODAY, 1, null, null)),
				"calendar.past");
	}

}
