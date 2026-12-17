package ao.kubatastay.notification;

import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Admins only (see SecurityConfig): the SMTP server and the address email comes from. */
@RestController
@RequestMapping("/api/v1/admin/mail-settings")
class MailSettingsController {

	private final MailSettingsService settings;

	MailSettingsController(MailSettingsService settings) {
		this.settings = settings;
	}

	@GetMapping
	MailSettingsView get() {
		return settings.view();
	}

	@PutMapping
	MailSettingsView save(@AuthenticationPrincipal Jwt jwt, @Validated @RequestBody MailSettingsRequest request) {
		return settings.save(UUID.fromString(jwt.getSubject()), request);
	}

	/** Sends one email with the settings in the form, before or without saving them. */
	@PostMapping("/test")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void test(@AuthenticationPrincipal Jwt jwt, @Validated @RequestBody TestRequest request) {
		settings.sendTest(UUID.fromString(jwt.getSubject()), request.settings(), request.to().strip());
	}

	record TestRequest(@NotNull @Valid MailSettingsRequest settings, @NotBlank @Email @Size(max = 255) String to) {
	}

}
