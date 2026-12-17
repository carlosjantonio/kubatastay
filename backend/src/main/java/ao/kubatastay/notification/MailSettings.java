package ao.kubatastay.notification;

import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;

import jakarta.mail.internet.InternetAddress;

/** Where email goes out (an SMTP server) and who it comes from. The password is in plain text here, never in the database. */
record MailSettings(String host, int port, Security security, String username, String password, String fromName,
		String fromAddress) {

	enum Security {

		/** Plain SMTP, as with Mailpit in development. */
		NONE,

		/** Starts plain and switches to TLS; usually port 587. */
		STARTTLS,

		/** TLS from the first byte (SMTPS); usually port 465. */
		SSL

	}

	boolean hasLogin() {
		return username != null && !username.isBlank();
	}

	/** The From header, with the name quoted or encoded where needed. */
	String from() {
		try {
			return new InternetAddress(fromAddress, fromName.isBlank() ? null : fromName, StandardCharsets.UTF_8.name())
				.toString();
		}
		catch (UnsupportedEncodingException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
