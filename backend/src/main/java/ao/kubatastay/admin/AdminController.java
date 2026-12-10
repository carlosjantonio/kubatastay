package ao.kubatastay.admin;

import java.time.LocalDate;
import java.util.UUID;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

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

import ao.kubatastay.admin.AdminViews.BookingRow;
import ao.kubatastay.admin.AdminViews.Overview;
import ao.kubatastay.admin.AdminViews.OwnerRow;
import ao.kubatastay.admin.AdminViews.Page;
import ao.kubatastay.booking.BookingStatus;
import ao.kubatastay.subscription.SubscriptionService;

/** Admins only (see SecurityConfig). Listings, documents, disputes and reviews have their own controllers. */
@RestController
@RequestMapping("/api/v1/admin")
class AdminController {

	private final AdminRepository admin;

	private final SubscriptionService subscriptions;

	AdminController(AdminRepository admin, SubscriptionService subscriptions) {
		this.admin = admin;
		this.subscriptions = subscriptions;
	}

	@GetMapping("/overview")
	Overview overview() {
		return admin.overview();
	}

	@GetMapping("/owners")
	Page<OwnerRow> owners(@RequestParam(defaultValue = "") String q,
			@RequestParam(defaultValue = "0") @Min(0) @Max(10_000) int page) {
		return admin.owners(q.strip(), page);
	}

	@GetMapping("/bookings")
	Page<BookingRow> bookings(@RequestParam(defaultValue = "") String q, @RequestParam(required = false) BookingStatus status,
			@RequestParam(defaultValue = "0") @Min(0) @Max(10_000) int page) {
		return admin.bookings(q.strip(), status, page);
	}

	@PutMapping("/owners/{id}/trial")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void changeTrial(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Validated @RequestBody TrialRequest request) {
		subscriptions.changeTrialEnd(UUID.fromString(jwt.getSubject()), id, request.endsOn());
	}

	record TrialRequest(@NotNull LocalDate endsOn) {
	}

}
