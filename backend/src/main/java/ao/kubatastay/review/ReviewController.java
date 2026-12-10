package ao.kubatastay.review;

import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import ao.kubatastay.booking.Booking.Party;
import ao.kubatastay.review.Reviews.ForHost;
import ao.kubatastay.review.Reviews.OfBooking;
import ao.kubatastay.review.Reviews.Page;

/** Reviews for everyone, for guests, under /host for owners and under /admin for admins only (see SecurityConfig). */
@RestController
@RequestMapping("/api/v1")
class ReviewController {

	private final ReviewService service;

	ReviewController(ReviewService service) {
		this.service = service;
	}

	private static UUID user(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}

	@GetMapping("/public/properties/{id}/reviews")
	Page ofProperty(@PathVariable UUID id, @RequestParam(defaultValue = "0") @Min(0) @Max(10_000) int page) {
		return service.ofProperty(id, page);
	}

	@GetMapping("/reviews")
	List<OfBooking> forGuest(@AuthenticationPrincipal Jwt jwt) {
		return service.forGuest(user(jwt));
	}

	@PostMapping("/bookings/{id}/review")
	@ResponseStatus(HttpStatus.CREATED)
	OfBooking writeAsGuest(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
			@Validated @RequestBody ReviewRequest request) {
		return service.write(Party.GUEST, user(jwt), id, request);
	}

	@GetMapping("/host/reviews")
	ForHost forHost(@AuthenticationPrincipal Jwt jwt) {
		return service.forHost(user(jwt));
	}

	@GetMapping("/host/bookings/{id}/guest-reviews")
	Page ofGuest(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
			@RequestParam(defaultValue = "0") @Min(0) @Max(10_000) int page) {
		return service.ofGuest(user(jwt), id, page);
	}

	@PostMapping("/host/bookings/{id}/review")
	@ResponseStatus(HttpStatus.CREATED)
	OfBooking writeAsHost(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
			@Validated @RequestBody ReviewRequest request) {
		return service.write(Party.HOST, user(jwt), id, request);
	}

	@PostMapping("/admin/reviews/{id}/hide")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void hide(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
		service.hide(user(jwt), id);
	}

	@PostMapping("/host/reviews/{id}/reply")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void reply(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Validated @RequestBody ReplyRequest request) {
		service.reply(user(jwt), id, request.text());
	}

}
