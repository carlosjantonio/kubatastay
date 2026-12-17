package ao.kubatastay.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import ao.kubatastay.TestcontainersConfiguration;
import ao.kubatastay.common.web.ApiException;
import ao.kubatastay.notification.MailSettings.Security;
import ao.kubatastay.user.Role;
import ao.kubatastay.user.User;
import ao.kubatastay.user.UserRepository;

/** Needs Docker: settings saved in PostgreSQL 18, email sent to a real SMTP server (Mailpit). */
@Tag("db")
@Testcontainers
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class MailSettingsFlowTests {

	@Container
	static final GenericContainer<?> mailpit = new GenericContainer<>("axllent/mailpit:latest").withExposedPorts(1025, 8025)
		.withEnv("MP_SMTP_AUTH_ACCEPT_ANY", "1")
		.withEnv("MP_SMTP_AUTH_ALLOW_INSECURE", "1");

	@DynamicPropertySource
	static void mail(DynamicPropertyRegistry registry) {
		registry.add("spring.mail.host", mailpit::getHost);
		registry.add("spring.mail.port", () -> mailpit.getMappedPort(1025));
		registry.add("kubatastay.mail-from", () -> "Env Sender <env@example.ao>");
	}

	@Autowired
	MailSettingsService settings;

	@Autowired
	EmailSender email;

	@Autowired
	UserRepository users;

	@Autowired
	JdbcTemplate jdbc;

	final HttpClient http = HttpClient.newHttpClient();

	@Test
	void anAdminMovesEmailToAnotherServerAndSender() throws Exception {
		UUID admin = users.save(new User("Admin", UUID.randomUUID() + "@example.ao", "+244923111222", "x", Set.of(Role.ADMIN)))
			.getId();
		String smtpHost = mailpit.getHost();
		int smtpPort = mailpit.getMappedPort(1025);

		// Nothing saved yet: the environment's settings
		MailSettingsView before = settings.view();
		assertThat(before.savedAt()).isNull();
		assertThat(before.fromAddress()).isEqualTo("env@example.ao");
		assertThat(before.fromName()).isEqualTo("Env Sender");
		email.send("guest@example.ao", "First", "Hello");
		assertThat(inbox()).contains("env@example.ao").contains("First");

		// Saved with a login: the password is stored encrypted and never shown
		MailSettingsView saved = settings.save(admin, new MailSettingsRequest(smtpHost, smtpPort, Security.NONE, "kubata",
				"s3cret-pass", "Reservas Kubata", "reservas@kubata.ao"));
		assertThat(saved.passwordSet()).isTrue();
		assertThat(saved.savedAt()).isNotNull();
		String stored = jdbc.queryForObject("SELECT password FROM mail_settings", String.class);
		assertThat(stored).isNotBlank().doesNotContain("s3cret-pass");
		assertThat(settings.current().settings().password()).isEqualTo("s3cret-pass");

		clearInbox();
		email.send("guest@example.ao", "Second", "Olá");
		assertThat(inbox()).contains("reservas@kubata.ao").contains("Reservas Kubata").doesNotContain("env@example.ao");

		// An empty password keeps the saved one, as long as the username stays
		settings.save(admin, new MailSettingsRequest(smtpHost, smtpPort, Security.NONE, "kubata", "", "Reservas",
				"reservas@kubata.ao"));
		assertThat(settings.current().settings().password()).isEqualTo("s3cret-pass");
		settings.save(admin, new MailSettingsRequest(smtpHost, smtpPort, Security.NONE, "other", null, "Reservas",
				"reservas@kubata.ao"));
		assertThat(settings.view().passwordSet()).isFalse();
		settings.save(admin, new MailSettingsRequest(smtpHost, smtpPort, Security.NONE, " ", null, "Reservas",
				"reservas@kubata.ao"));
		assertThat(settings.view().username()).isEmpty();

		// A test email waits for the server and says why it failed
		clearInbox();
		settings.sendTest(admin, new MailSettingsRequest(smtpHost, smtpPort, Security.NONE, null, null, "Teste",
				"teste@kubata.ao"), "admin@example.ao");
		assertThat(inbox()).contains("teste@kubata.ao").contains("admin@example.ao");
		assertThatThrownBy(() -> settings.sendTest(admin,
				new MailSettingsRequest(smtpHost, 1, Security.NONE, null, null, "", "teste@kubata.ao"), "admin@example.ao"))
			.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo("mail.sendFailed"));
		// Testing does not change what is saved
		assertThat(settings.view().fromAddress()).isEqualTo("reservas@kubata.ao");
	}

	private String inbox() throws Exception {
		return http.send(HttpRequest.newBuilder(api()).build(), BodyHandlers.ofString()).body();
	}

	private void clearInbox() throws Exception {
		http.send(HttpRequest.newBuilder(api()).DELETE().build(), BodyHandlers.discarding());
	}

	private URI api() {
		return URI.create("http://" + mailpit.getHost() + ":" + mailpit.getMappedPort(8025) + "/api/v1/messages");
	}

}
