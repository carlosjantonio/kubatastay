package ao.kubatastay.availability;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import ao.kubatastay.availability.BookedRooms.Booked;

/** Works out the price and availability of each night for one unit. Plain logic, no database. */
public final class UnitCalendar {

	private final UnitPricing pricing;

	private final int unitCount;

	private final Map<LocalDate, CalendarDay> changes;

	private final Collection<Booked> booked;

	public UnitCalendar(UnitPricing pricing, int unitCount, Collection<CalendarDay> changes, Collection<Booked> booked) {
		this.pricing = pricing;
		this.unitCount = unitCount;
		this.changes = changes.stream().collect(Collectors.toMap(CalendarDay::getDay, Function.identity()));
		this.booked = booked;
	}

	/**
	 * price is null until the owner sets prices; such a night cannot be sold.
	 * availableUnits is what is left after bookedUnits.
	 */
	public record Night(LocalDate date, Long price, int availableUnits, int bookedUnits, boolean changed) {

		public boolean isSellable(int units) {
			return price != null && availableUnits >= units;
		}

	}

	public Night night(LocalDate date) {
		CalendarDay change = changes.get(date);
		// The owner may have lowered the room count after opening more rooms for a night.
		int forSale = change == null || change.getAvailableUnits() == null ? unitCount
				: Math.min(change.getAvailableUnits(), unitCount);
		Long price = pricing == null ? null : defaultPrice(date);
		if (pricing != null && change != null && change.getPrice() != null) {
			price = change.getPrice();
		}
		int taken = booked.stream().filter(b -> b.covers(date)).mapToInt(Booked::rooms).sum();
		return new Night(date, price, Math.max(0, forSale - taken), taken, change != null);
	}

	/** Nights from "from" to "to", both included. */
	public List<Night> nights(LocalDate from, LocalDate to) {
		return from.datesUntil(to.plusDays(1)).map(this::night).toList();
	}

	private long defaultPrice(LocalDate date) {
		return isWeekendNight(date) && pricing.getWeekendPrice() != null ? pricing.getWeekendPrice()
				: pricing.getBasePrice();
	}

	/** Weekend nights are Friday and Saturday: the nights people stay over for a weekend. */
	static boolean isWeekendNight(LocalDate date) {
		return date.getDayOfWeek() == DayOfWeek.FRIDAY || date.getDayOfWeek() == DayOfWeek.SATURDAY;
	}

}
