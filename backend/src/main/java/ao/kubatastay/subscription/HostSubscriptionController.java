package ao.kubatastay.subscription;

import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Hosts and property managers only (see SecurityConfig). */
@RestController
@RequestMapping("/api/v1/host/subscription")
class HostSubscriptionController {

	private final SubscriptionService service;

	HostSubscriptionController(SubscriptionService service) {
		this.service = service;
	}

	@GetMapping
	SubscriptionResponse get(@AuthenticationPrincipal Jwt jwt) {
		return service.get(UUID.fromString(jwt.getSubject()));
	}

}
