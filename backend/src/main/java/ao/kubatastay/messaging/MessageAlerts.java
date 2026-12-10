package ao.kubatastay.messaging;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.MessageSource;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import ao.kubatastay.messaging.ConversationRepository.Alert;
import ao.kubatastay.messaging.ConversationResponse.Side;
import ao.kubatastay.notification.EmailSender;
import ao.kubatastay.user.User;
import ao.kubatastay.user.UserRepository;

/**
 * Emails people about messages they have not opened after a short while. Those
 * with the chat open get no email, and nobody gets a second one before reading.
 */
@Component
class MessageAlerts {

	private final ConversationRepository conversations;

	private final UserRepository users;

	private final EmailSender email;

	private final MessageSource messages;

	private final Clock clock;

	private final Duration delay;

	private final String frontendUrl;

	MessageAlerts(ConversationRepository conversations, UserRepository users, EmailSender email, MessageSource messages,
			Clock clock, @Value("${kubatastay.messaging.email-delay}") Duration delay,
			@Value("${kubatastay.frontend-url}") String frontendUrl) {
		this.conversations = conversations;
		this.users = users;
		this.email = email;
		this.messages = messages;
		this.clock = clock;
		this.delay = delay;
		this.frontendUrl = frontendUrl;
	}

	@Scheduled(fixedDelayString = "PT30S")
	void run() {
		Instant since = clock.instant().minus(delay);
		for (Side side : Side.values()) {
			conversations.claimAlerts(side, since).forEach(this::send);
		}
	}

	private void send(Alert alert) {
		User to = users.findById(alert.recipientId()).orElseThrow();
		Locale locale = Locale.forLanguageTag(to.getLocale());
		email.send(to.getEmail(), text(locale, "subject", alert.senderName(), alert.propertyTitle()),
				text(locale, "body", to.getFullName(), alert.senderName(), alert.propertyTitle(), alert.text(),
						frontendUrl + "/messages/" + alert.conversationId()));
	}

	private String text(Locale locale, String key, Object... args) {
		return messages.getMessage("email.message." + key, args, locale);
	}

}
