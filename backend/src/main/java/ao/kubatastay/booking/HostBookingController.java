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

/** Bookings of an owner's listings. Hosts and property managers only (see SecurityConfig). */
@RestController
@RequestMapping("/api/v1/host")
class HostBookingController {

	private final BookingService service;

	HostBookingController(BookingService service) {
		this.service = service;
	}

	private static UUID owner(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}

	@GetMapping("/bookings")
	List<BookingResponse> list(@AuthenticationPrincipal Jwt jwt) {
		return service.listForHost(owner(jwt));
	}

	@PostMapping("/properties/{propertyId}/bookings")
	@ResponseStatus(HttpStatus.CREATED)
	BookingResponse log(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID propertyId,
			@Validated @RequestBody LoggedBookingRequest request) {
		return service.log(owner(jwt), propertyId, request);
	}

	@PostMapping("/bookings/{id}/confirm")
	BookingResponse confirm(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
		return service.confirm(owner(jwt), id);
	}

	@PostMapping("/bookings/{id}/decline")
	BookingResponse decline(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
			@Validated @RequestBody ReasonRequest request) {
		return service.decline(owner(jwt), id, request.reason());
	}

	@PostMapping("/bookings/{id}/cancel")
	BookingResponse cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
			@Validated @RequestBody ReasonRequest request) {
		return service.cancelAsHost(owner(jwt), id, request.reason());
	}

	@PostMapping("/bookings/{id}/check-in")
	BookingResponse checkIn(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
		return service.checkIn(owner(jwt), id);
	}

	@PostMapping("/bookings/{id}/no-show")
	BookingResponse noShow(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
		return service.noShow(owner(jwt), id);
	}

	@PostMapping("/bookings/{id}/complete")
	BookingResponse complete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
		return service.complete(owner(jwt), id);
	}

}
