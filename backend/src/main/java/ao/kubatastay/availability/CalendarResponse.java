package ao.kubatastay.availability;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** The owner's view: exact unit counts and which nights were changed by hand. */
public record CalendarResponse(String currency, LocalDate today, LocalDate from, LocalDate to, List<Unit> units) {

	public record Unit(UUID roomTypeId, String name, int unitCount, Pricing pricing, List<UnitCalendar.Night> nights) {
	}

	public record Pricing(long basePrice, Long weekendPrice, int minStay, long cleaningFee) {

		static Pricing from(UnitPricing p) {
			return p == null ? null
					: new Pricing(p.getBasePrice(), p.getWeekendPrice(), p.getMinStay(), p.getCleaningFee());
		}

	}

}
