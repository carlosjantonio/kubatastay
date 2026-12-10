package ao.kubatastay.booking;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The signed-in person's own stays. Owners can be guests too. */
@RestController
@RequestMapping("/api/v1/bookings")
class GuestBookingController {

	private final BookingService service;

	GuestBookingController(BookingService service) {
		this.service = service;
	}

	private static UUID user(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	BookingResponse request(@AuthenticationPrincipal Jwt jwt, @Validated @RequestBody BookingRequest request) {
		return service.request(user(jwt), request);
	}

	@GetMapping
	List<BookingResponse> list(@AuthenticationPrincipal Jwt jwt) {
		return service.listForGuest(user(jwt));
	}

	@GetMapping("/{id}")
	BookingResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
		return service.getForGuest(user(jwt), id);
	}

	@PostMapping("/{id}/cancel")
	BookingResponse cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
			@Validated @RequestBody ReasonRequest request) {
		return service.cancelAsGuest(user(jwt), id, request.reason());
	}

}
