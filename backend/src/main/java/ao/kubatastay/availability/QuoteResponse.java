package ao.kubatastay.availability;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * What a stay costs. When it cannot be booked, available is false and reason
 * says why; the price is still given when every night has one.
 */
public record QuoteResponse(UUID roomTypeId, LocalDate checkIn, LocalDate checkOut, int rooms, int guests,
		boolean available, Reason reason, int minStay, List<NightPrice> nights, Long subtotal, long cleaningFee,
		Long total, String currency) {

	public enum Reason {

		NO_PRICE, NOT_AVAILABLE, MIN_STAY, TOO_MANY_GUESTS

	}

	/** price is for one room (or the home) for one night. */
	public record NightPrice(LocalDate date, Long price) {
	}

}
