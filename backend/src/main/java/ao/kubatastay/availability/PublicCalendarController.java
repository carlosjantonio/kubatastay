package ao.kubatastay.availability;

import java.time.LocalDate;
import java.util.UUID;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Free nights and the price of a stay, for live listings. No login needed. */
@RestController
@RequestMapping("/api/v1/public/properties/{id}")
class PublicCalendarController {

	private final CalendarService service;

	PublicCalendarController(CalendarService service) {
		this.service = service;
	}

	@GetMapping("/calendar")
	PublicCalendarResponse calendar(@PathVariable UUID id, @RequestParam LocalDate from, @RequestParam LocalDate to) {
		return service.getPublic(id, from, to);
	}

	@GetMapping("/quote")
	QuoteResponse quote(@PathVariable UUID id, @RequestParam(required = false) UUID roomTypeId,
			@RequestParam LocalDate checkIn, @RequestParam LocalDate checkOut,
			@RequestParam(defaultValue = "1") @Min(1) @Max(100) int rooms,
			@RequestParam(defaultValue = "1") @Min(1) @Max(1000) int guests) {
		return service.quote(id, roomTypeId, checkIn, checkOut, rooms, guests);
	}

}
