package ao.kubatastay.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.stereotype.Component;

import ao.kubatastay.notification.MailSettingsService.Current;

/**
 * Sends plain-text email through the server and from the address in Admin > Email.
 * A failure is logged and never undoes what the email is about.
 */
@Component
public class EmailSender {

	private static final Logger log = LoggerFactory.getLogger(EmailSender.class);

	private final MailSettingsService settings;

	EmailSender(MailSettingsService settings) {
		this.settings = settings;
	}

	public void send(String to, String subject, String body) {
		try {
			Current mail = settings.current();
			SimpleMailMessage message = new SimpleMailMessage();
			message.setFrom(mail.settings().from());
			message.setTo(to);
			// Subjects contain listing titles; a line break there could add headers.
			message.setSubject(subject.replaceAll("\\R", " "));
			message.setText(body);
			mail.sender().send(message);
		}
		catch (MailException | DataAccessException ex) {
			log.error("Could not send email \"{}\"", subject, ex);
		}
	}

}
