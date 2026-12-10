package ao.kubatastay.availability;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** The guest's view: whether a night is free, not how many rooms the owner has left. */
public record PublicCalendarResponse(String currency, LocalDate today, LocalDate from, LocalDate to,
		List<Unit> units) {

	public record Unit(UUID roomTypeId, String name, CalendarResponse.Pricing pricing, List<Night> nights) {
	}

	public record Night(LocalDate date, Long price, boolean available) {

		static Night from(UnitCalendar.Night n) {
			return new Night(n.date(), n.price(), n.isSellable(1));
		}

	}

}
