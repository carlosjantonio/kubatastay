package ao.kubatastay.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.support.ResourceBundleMessageSource;

import ao.kubatastay.messaging.ConversationRepository.Alert;
import ao.kubatastay.messaging.ConversationResponse.Side;
import ao.kubatastay.notification.EmailSender;
import ao.kubatastay.user.Role;
import ao.kubatastay.user.User;
import ao.kubatastay.user.UserRepository;

/** The email about an unread message, with the real texts; no database. */
class MessageAlertsTests {

	@Test
	void emailsWhoeverHasNotReadAfterTheDelay() {
		Instant now = Instant.parse("2027-01-04T09:00:00Z");
		ConversationRepository conversations = mock();
		UserRepository users = mock();
		EmailSender email = mock();
		var texts = new ResourceBundleMessageSource();
		texts.setBasename("i18n/messages");
		texts.setDefaultEncoding("UTF-8");
		texts.setFallbackToSystemLocale(false);
		User host = new User("Ana Silva", "ana@example.ao", "+244923000002", "x", Set.of(Role.HOST));
		UUID id = UUID.randomUUID();
		when(users.findById(host.getId())).thenReturn(Optional.of(host));
		when(conversations.claimAlerts(Side.HOST, now.minusSeconds(120)))
			.thenReturn(List.of(new Alert(id, host.getId(), "Rui Neto", "Hotel Baía", "Há {estacionamento}? É p'ra 2")));

		new MessageAlerts(conversations, users, email, texts, Clock.fixed(now, ZoneOffset.UTC), Duration.ofMinutes(2),
				"http://localhost:5173")
			.run();

		ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
		verify(email).send(eq("ana@example.ao"), eq("Nova mensagem de Rui Neto sobre Hotel Baía"), body.capture());
		assertThat(body.getValue()).startsWith("Olá Ana Silva,\n\nRui Neto escreveu-lhe sobre Hotel Baía:")
			.contains("Há {estacionamento}? É p'ra 2", "http://localhost:5173/messages/" + id);
		verifyNoMoreInteractions(email);
	}

}
