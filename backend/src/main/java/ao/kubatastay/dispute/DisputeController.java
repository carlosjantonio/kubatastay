package ao.kubatastay.dispute;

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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import ao.kubatastay.dispute.Disputes.ForAdmin;
import ao.kubatastay.dispute.Disputes.ForGuest;
import ao.kubatastay.dispute.Disputes.ReportRequest;
import ao.kubatastay.dispute.Disputes.ResolveRequest;

/** For the guest of a booking, and under /admin for admins only (see SecurityConfig). */
@RestController
@RequestMapping("/api/v1")
class DisputeController {

	private final DisputeService service;

	DisputeController(DisputeService service) {
		this.service = service;
	}

	private static UUID user(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}

	@GetMapping("/bookings/{id}/dispute")
	ForGuest get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
		return service.get(user(jwt), id);
	}

	@PostMapping("/bookings/{id}/dispute")
	@ResponseStatus(HttpStatus.CREATED)
	ForGuest report(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
			@Validated @RequestBody ReportRequest request) {
		return service.report(user(jwt), id, request);
	}

	@GetMapping("/admin/disputes")
	List<ForAdmin> list(@RequestParam(defaultValue = "true") boolean open) {
		return service.list(open);
	}

	@PostMapping("/admin/disputes/{id}/resolve")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void resolve(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
			@Validated @RequestBody ResolveRequest request) {
		service.resolve(user(jwt), id, request.resolution());
	}

}
