package ao.kubatastay.availability;

import java.util.UUID;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Prices in whole kwanza. roomTypeId is required for hotels and guesthouses and left out for homes. */
public record PricingRequest(
		UUID roomTypeId,
		@NotNull @Min(1) @Max(MAX_PRICE) Long basePrice,
		@Min(1) @Max(MAX_PRICE) Long weekendPrice,
		@Min(1) @Max(30) Integer minStay,
		@Min(0) @Max(MAX_PRICE) Long cleaningFee) {

	static final long MAX_PRICE = 100_000_000;

}
