package ao.kubatastay.notification;

import java.time.Instant;

import ao.kubatastay.notification.MailSettings.Security;

/**
 * The email settings as an admin sees them: never the password, only whether
 * there is one. savedAt is null while the environment's settings apply.
 */
record MailSettingsView(String host, int port, Security security, String username, boolean passwordSet, String fromName,
		String fromAddress, Instant savedAt) {

	static MailSettingsView of(MailSettings settings, Instant savedAt) {
		return new MailSettingsView(settings.host(), settings.port(), settings.security(),
				settings.username() == null ? "" : settings.username(), settings.password() != null
						&& !settings.password().isEmpty(),
				settings.fromName(), settings.fromAddress(), savedAt);
	}

}
