package ao.kubatastay.availability;

import java.time.LocalDate;
import java.util.UUID;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Changes every night from "from" to "to", both included. */
public record CalendarChangeRequest(
		UUID roomTypeId,
		@NotNull LocalDate from,
		@NotNull LocalDate to,
		@NotNull Action action,
		@Min(1) @Max(PricingRequest.MAX_PRICE) Long price,
		@Min(0) Integer availableUnits) {

	public enum Action {

		/** Special price for these nights. */
		SET_PRICE,
		/** How many units are for sale; 0 closes the nights. */
		SET_AVAILABILITY,
		/** Back to the default price and full availability. */
		RESET

	}

	@AssertTrue(message = "price is required for SET_PRICE, availableUnits for SET_AVAILABILITY")
	boolean isValueGiven() {
		return action == null || switch (action) {
			case SET_PRICE -> price != null;
			case SET_AVAILABILITY -> availableUnits != null;
			case RESET -> true;
		};
	}

}
