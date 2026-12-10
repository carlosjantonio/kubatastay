package ao.kubatastay.verification;

import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.core.io.InputStreamResource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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

import ao.kubatastay.verification.Verification.Document;
import ao.kubatastay.verification.Verification.Status;

/** Admins only (see SecurityConfig). */
@RestController
@RequestMapping("/api/v1/admin/verifications")
class AdminVerificationController {

	private final VerificationService service;

	AdminVerificationController(VerificationService service) {
		this.service = service;
	}

	private static UUID admin(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}

	@GetMapping
	List<VerificationResponse.ForAdmin> list(@RequestParam(defaultValue = "PENDING") Status status) {
		return service.list(status);
	}

	/** Never cached: these are identity documents. */
	@GetMapping("/{ownerId}/documents/{document}")
	ResponseEntity<InputStreamResource> document(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID ownerId,
			@PathVariable Document document) {
		VerificationService.OpenDocument open = service.open(admin(jwt), ownerId, document);
		return ResponseEntity.ok()
			.contentType(MediaType.parseMediaType(open.contentType()))
			.cacheControl(CacheControl.noStore())
			.header("X-Content-Type-Options", "nosniff")
			.body(new InputStreamResource(open.content()));
	}

	@PostMapping("/{ownerId}/approve")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void approve(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID ownerId) {
		service.approve(admin(jwt), ownerId);
	}

	@PostMapping("/{ownerId}/reject")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void reject(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID ownerId,
			@Validated @RequestBody RejectRequest request) {
		service.reject(admin(jwt), ownerId, request.reason());
	}

	record RejectRequest(@NotBlank @Size(max = 500) String reason) {
	}

}
