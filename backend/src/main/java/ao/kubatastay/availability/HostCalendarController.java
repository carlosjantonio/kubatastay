package ao.kubatastay.availability;

import java.time.LocalDate;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Prices and calendar of an owner's own listing. Hosts and property managers only (see SecurityConfig). */
@RestController
@RequestMapping("/api/v1/host/properties/{id}")
class HostCalendarController {

	private final CalendarService service;

	HostCalendarController(CalendarService service) {
		this.service = service;
	}

	private static UUID owner(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}

	@GetMapping("/calendar")
	CalendarResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestParam LocalDate from,
			@RequestParam LocalDate to) {
		return service.getMine(owner(jwt), id, from, to);
	}

	@PutMapping("/calendar")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void change(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
			@Validated @RequestBody CalendarChangeRequest request) {
		service.change(owner(jwt), id, request);
	}

	@PutMapping("/pricing")
	CalendarResponse.Pricing savePricing(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
			@Validated @RequestBody PricingRequest request) {
		return service.savePricing(owner(jwt), id, request);
	}

}
