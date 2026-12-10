package ao.kubatastay.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.support.ResourceBundleMessageSource;

import ao.kubatastay.user.Role;
import ao.kubatastay.user.User;
import ao.kubatastay.user.UserRepository;

/** The real texts of the short emails; nothing is sent and no database. */
class NoticesTests {

	@Test
	void everyKindHasAReadableTextAndALink() {
		UserRepository users = mock();
		var texts = new ResourceBundleMessageSource();
		texts.setBasename("i18n/messages");
		texts.setDefaultEncoding("UTF-8");
		texts.setFallbackToSystemLocale(false);
		User ana = new User("Ana Silva", "ana@example.ao", "+244923000002", "x", Set.of(Role.HOST));
		when(users.findById(ana.getId())).thenReturn(Optional.of(ana));

		for (String kind : List.of("verification.approved", "verification.rejected", "listing.approved", "listing.rejected",
				"listing.paused", "listing.resumed", "trial.changed", "dispute.opened.host", "dispute.opened.admin",
				"dispute.resolved")) {
			EmailSender email = mock();
			new Notices(users, email, texts, e -> {
			}, "http://localhost:5173")
				.on(new Notices.Notice(ana.getId(), kind, "/host", new Object[] { "Um", "Dois {x} d'água", "Três" }));
			ArgumentCaptor<String> subject = ArgumentCaptor.forClass(String.class);
			ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
			verify(email).send(any(), subject.capture(), body.capture());
			assertThat(subject.getValue()).doesNotContain("{0}", "{1}", "{2}", "email.notice");
			assertThat(body.getValue()).startsWith("Olá Ana Silva,\n\n")
				.contains("http://localhost:5173/host")
				.doesNotContain("{0}", "{1}", "{2}", "{3}");
		}
	}

}
