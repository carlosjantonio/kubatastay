package ao.kubatastay.property;

import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Listing review. Admins only (see SecurityConfig). */
@RestController
@RequestMapping("/api/v1/admin/properties")
class AdminPropertyController {

	private final PropertyService service;

	AdminPropertyController(PropertyService service) {
		this.service = service;
	}

	@GetMapping
	List<PropertyResponse> list(@RequestParam(defaultValue = "PENDING_REVIEW") ListingStatus status) {
		return service.listByStatus(status);
	}

	@GetMapping("/{id}")
	PropertyResponse get(@PathVariable UUID id) {
		return service.getForAdmin(id);
	}

	@PostMapping("/{id}/approve")
	PropertyResponse approve(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
		return service.approve(UUID.fromString(jwt.getSubject()), id);
	}

	@PostMapping("/{id}/reject")
	PropertyResponse reject(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
			@Validated @RequestBody RejectRequest request) {
		return service.reject(UUID.fromString(jwt.getSubject()), id, request.reason());
	}

	record RejectRequest(@NotBlank @Size(max = 500) String reason) {
	}

}
