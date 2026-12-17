package ao.kubatastay.auth;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import ao.kubatastay.user.UserResponse;

/** The signed-in person's own account. GET /api/v1/me is in the user package. */
@RestController
@RequestMapping("/api/v1/me")
class AccountController {

	private final AccountService accounts;

	AccountController(AccountService accounts) {
		this.accounts = accounts;
	}

	@PutMapping("/profile")
	UserResponse profile(@AuthenticationPrincipal Jwt jwt, @Validated @RequestBody ProfileRequest request) {
		return accounts.updateProfile(userId(jwt), request);
	}

	@PutMapping("/email")
	UserResponse email(@AuthenticationPrincipal Jwt jwt, @Validated @RequestBody ChangeEmailRequest request) {
		return accounts.changeEmail(userId(jwt), request);
	}

	@PutMapping("/phone")
	UserResponse phone(@AuthenticationPrincipal Jwt jwt, @Validated @RequestBody ChangePhoneRequest request) {
		return accounts.changePhone(userId(jwt), request);
	}

	@PutMapping("/password")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void password(@AuthenticationPrincipal Jwt jwt, @Validated @RequestBody ChangePasswordRequest request) {
		accounts.changePassword(userId(jwt), request);
	}

	private static UUID userId(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}

}
