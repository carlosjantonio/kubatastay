package ao.kubatastay.booking;

import java.time.LocalDate;
import java.util.UUID;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** A guest's request. expectedTotal is the price they were shown, so a change is never a surprise. */
public record BookingRequest(
		@NotNull UUID propertyId,
		UUID roomTypeId,
		@NotNull LocalDate checkIn,
		@NotNull LocalDate checkOut,
		@NotNull @Min(1) @Max(100) Integer rooms,
		@NotNull @Min(1) @Max(1000) Integer guests,
		@NotNull Long expectedTotal,
		@Size(max = 1000) String message) {
}
