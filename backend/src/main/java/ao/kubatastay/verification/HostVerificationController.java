package ao.kubatastay.verification;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import ao.kubatastay.verification.Verification.IdType;

/** Hosts and property managers only (see SecurityConfig). */
@RestController
@RequestMapping("/api/v1/host/verification")
class HostVerificationController {

	private final VerificationService service;

	HostVerificationController(VerificationService service) {
		this.service = service;
	}

	@GetMapping
	VerificationResponse get(@AuthenticationPrincipal Jwt jwt) {
		return service.get(UUID.fromString(jwt.getSubject()));
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	VerificationResponse submit(@AuthenticationPrincipal Jwt jwt, @RequestParam IdType idType,
			@RequestParam MultipartFile id, @RequestParam MultipartFile proof) {
		return service.submit(UUID.fromString(jwt.getSubject()), idType, id, proof);
	}

}
