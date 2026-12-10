package ao.kubatastay.search;

import java.time.LocalDate;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/** Query parameters. Everything is optional; prices are whole kwanza per night. */
public record SearchRequest(
		@Size(max = 100) String q,
		LocalDate checkIn,
		LocalDate checkOut,
		@Min(1) @Max(50) Integer guests,
		StayType type,
		@Min(0) Long minPrice,
		@Min(0) Long maxPrice,
		@Min(0) @Max(1000) Integer page,
		@Min(1) @Max(50) Integer size) {

	public SearchRequest {
		guests = guests == null ? 1 : guests;
		page = page == null ? 0 : page;
		size = size == null ? 20 : size;
	}

}
