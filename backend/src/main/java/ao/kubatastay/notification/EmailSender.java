package ao.kubatastay.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/** Sends plain-text email. A failure is logged and never undoes what the email is about. */
@Component
public class EmailSender {

	private static final Logger log = LoggerFactory.getLogger(EmailSender.class);

	private final JavaMailSender mail;

	private final String from;

	EmailSender(JavaMailSender mail, @Value("${kubatastay.mail-from}") String from) {
		this.mail = mail;
		this.from = from;
	}

	public void send(String to, String subject, String body) {
		SimpleMailMessage message = new SimpleMailMessage();
		message.setFrom(from);
		message.setTo(to);
		// Subjects contain listing titles; a line break there could add headers.
		message.setSubject(subject.replaceAll("\\R", " "));
		message.setText(body);
		try {
			mail.send(message);
		}
		catch (MailException ex) {
			log.error("Could not send email \"{}\"", subject, ex);
		}
	}

}
