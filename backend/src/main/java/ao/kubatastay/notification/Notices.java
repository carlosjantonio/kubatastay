package ao.kubatastay.notification;

import java.util.Locale;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.MessageSource;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import ao.kubatastay.user.User;
import ao.kubatastay.user.UserRepository;

/**
 * Short emails with a link into the app, in the reader's language. The texts are
 * email.notice.&lt;kind&gt;.subject and .body; {0} is always the reader's name.
 */
@Component
public class Notices {

	private final UserRepository users;

	private final EmailSender email;

	private final MessageSource messages;

	private final ApplicationEventPublisher events;

	private final String frontendUrl;

	Notices(UserRepository users, EmailSender email, MessageSource messages, ApplicationEventPublisher events,
			@Value("${kubatastay.frontend-url}") String frontendUrl) {
		this.users = users;
		this.email = email;
		this.messages = messages;
		this.events = events;
		this.frontendUrl = frontendUrl;
	}

	/** address is null for the user's own email address. */
	record Notice(UUID userId, String address, String kind, String path, Object[] details) {
	}

	/** Call inside a transaction: it goes out in the background once that is saved. Details start at {1}. */
	public void send(UUID userId, String kind, String path, Object... details) {
		events.publishEvent(new Notice(userId, null, kind, path, details));
	}

	/** As send, but to another address, such as the one the user just replaced. */
	public void sendTo(String address, UUID userId, String kind, String path, Object... details) {
		events.publishEvent(new Notice(userId, address, kind, path, details));
	}

	@Async
	@TransactionalEventListener
	@Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
	public void on(Notice notice) {
		User to = users.findById(notice.userId()).orElseThrow();
		Locale locale = Locale.forLanguageTag(to.getLocale());
		Object[] args = new Object[notice.details().length + 1];
		args[0] = to.getFullName();
		System.arraycopy(notice.details(), 0, args, 1, notice.details().length);
		String body = text(locale, "hello", args) + "\n\n" + text(locale, notice.kind() + ".body", args) + "\n\n"
				+ frontendUrl + notice.path() + "\n\nKubata Stay\n";
		email.send(notice.address() != null ? notice.address() : to.getEmail(), text(locale, notice.kind() + ".subject", args), body);
	}

	private String text(Locale locale, String key, Object[] args) {
		return messages.getMessage("email.notice." + key, args, locale);
	}

}
