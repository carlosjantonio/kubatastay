package ao.kubatastay.notification;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import ao.kubatastay.notification.MailSettings.Security;

/**
 * What an admin sends to change the email settings. An empty password keeps the
 * one in use; without a username no password is kept.
 */
record MailSettingsRequest(@NotBlank @Size(max = 255) @Pattern(regexp = "[A-Za-z0-9.\\-\\[\\]:]+") String host,
		@NotNull @Min(1) @Max(65535) Integer port, @NotNull Security security, @Size(max = 255) String username,
		@Size(max = 500) String password, @Size(max = 100) @Pattern(regexp = "[^\\r\\n]*") String fromName,
		@NotBlank @Email @Size(max = 255) String fromAddress) {

	String fromNameOrEmpty() {
		return fromName == null ? "" : fromName.strip();
	}

	String usernameOrNull() {
		return username == null || username.isBlank() ? null : username.strip();
	}

}
