package ao.kubatastay.auth;

import java.util.UUID;

import jakarta.validation.constraints.NotBlank;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me/phone")
class PhoneVerificationController {

	private final PhoneVerificationService verification;

	PhoneVerificationController(PhoneVerificationService verification) {
		this.verification = verification;
	}

	@PostMapping("/send-code")
	@ResponseStatus(HttpStatus.ACCEPTED)
	void sendCode(@AuthenticationPrincipal Jwt jwt) {
		verification.sendCode(UUID.fromString(jwt.getSubject()));
	}

	@PostMapping("/verify")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void verify(@AuthenticationPrincipal Jwt jwt, @Validated @RequestBody VerifyRequest request) {
		verification.verify(UUID.fromString(jwt.getSubject()), request.code());
	}

	record VerifyRequest(@NotBlank String code) {
	}

}
