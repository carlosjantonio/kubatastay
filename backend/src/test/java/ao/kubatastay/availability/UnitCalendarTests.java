package ao.kubatastay.availability;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import ao.kubatastay.availability.UnitCalendar.Night;

/** Price and availability per night. No Spring, no database. */
class UnitCalendarTests {

	static final LocalDate THURSDAY = LocalDate.of(2027, 1, 7);

	static final UnitPricing PRICING = new UnitPricing(UUID.randomUUID(), null,
			new PricingRequest(null, 40_000L, 55_000L, 2, 5_000L));

	private static CalendarDay change(LocalDate day, Long price, Integer units) {
		return new CalendarDay(UUID.randomUUID(), null, day, price, units);
	}

	@Test
	void fridayAndSaturdayNightsUseTheWeekendPrice() {
		var calendar = new UnitCalendar(PRICING, 3, List.of(), List.of());
		assertThat(calendar.nights(THURSDAY, THURSDAY.plusDays(3))).extracting(Night::price)
			.containsExactly(40_000L, 55_000L, 55_000L, 40_000L);
	}

	@Test
	void withoutAWeekendPriceEveryNightCostsTheSame() {
		var flat = new UnitPricing(UUID.randomUUID(), null, new PricingRequest(null, 40_000L, null, null, null));
		assertThat(new UnitCalendar(flat, 1, List.of(), List.of()).night(THURSDAY.plusDays(1)).price()).isEqualTo(40_000L);
		assertThat(flat.getMinStay()).isEqualTo(1);
		assertThat(flat.getCleaningFee()).isZero();
	}

	@Test
	void aSpecialPriceWinsOverTheWeekendPrice() {
		LocalDate friday = THURSDAY.plusDays(1);
		Night night = new UnitCalendar(PRICING, 3, List.of(change(friday, 90_000L, null)), List.of()).night(friday);
		assertThat(night.price()).isEqualTo(90_000L);
		assertThat(night.availableUnits()).isEqualTo(3);
		assertThat(night.changed()).isTrue();
	}

	@Test
	void aClosedNightCannotBeSoldButKeepsItsPrice() {
		Night night = new UnitCalendar(PRICING, 3, List.of(change(THURSDAY, null, 0)), List.of()).night(THURSDAY);
		assertThat(night.isSellable(1)).isFalse();
		assertThat(night.price()).isEqualTo(40_000L);
	}

	@Test
	void neverMoreUnitsThanTheOwnerHasNow() {
		Night night = new UnitCalendar(PRICING, 2, List.of(change(THURSDAY, null, 5)), List.of()).night(THURSDAY);
		assertThat(night.availableUnits()).isEqualTo(2);
		assertThat(night.isSellable(2)).isTrue();
		assertThat(night.isSellable(3)).isFalse();
	}

	@Test
	void nightsWithoutPricingCannotBeSold() {
		Night night = new UnitCalendar(null, 2, List.of(change(THURSDAY, 50_000L, null)), List.of()).night(THURSDAY);
		assertThat(night.price()).isNull();
		assertThat(night.isSellable(1)).isFalse();
	}

	@Test
	void bookedRoomsAreTakenFromTheOnesForSaleUntilCheckOut() {
		var stay = new BookedRooms.Booked(UUID.randomUUID(), null, THURSDAY, THURSDAY.plusDays(2), 2);
		var calendar = new UnitCalendar(PRICING, 5, List.of(change(THURSDAY.plusDays(1), null, 1)), List.of(stay));
		assertThat(calendar.nights(THURSDAY, THURSDAY.plusDays(2))).extracting(Night::availableUnits).containsExactly(3, 0, 5);
		assertThat(calendar.nights(THURSDAY, THURSDAY.plusDays(2))).extracting(Night::bookedUnits).containsExactly(2, 2, 0);
	}

}
