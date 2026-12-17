package ao.kubatastay.notification;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.UUID;

import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.mail.autoconfigure.MailProperties;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.security.crypto.encrypt.Encryptors;
import org.springframework.security.crypto.encrypt.TextEncryptor;
import org.springframework.stereotype.Service;

import ao.kubatastay.common.web.ApiException;
import ao.kubatastay.notification.MailSettings.Security;
import ao.kubatastay.user.UserRepository;

/**
 * The SMTP server and sender address in use. An admin's saved settings win; until
 * there are any, the MAIL_* environment variables apply.
 */
@Service
public class MailSettingsService {

	private static final Logger log = LoggerFactory.getLogger(MailSettingsService.class);

	/** Hex; the key itself comes from kubatastay.settings-secret. */
	private static final String SALT = "6b75626174612d6d61696c2d73657474696e6773";

	private static final String TIMEOUT_MS = "15000";

	private final JdbcClient jdbc;

	private final MailProperties environment;

	private final String environmentFrom;

	private final TextEncryptor encryptor;

	private final UserRepository users;

	private final MessageSource messages;

	private final Clock clock;

	/** Built on first use and again after every save. */
	private volatile Current current;

	record Current(MailSettings settings, Instant savedAt, JavaMailSender sender) {
	}

	MailSettingsService(JdbcClient jdbc, MailProperties environment, @Value("${kubatastay.mail-from}") String environmentFrom,
			@Value("${kubatastay.settings-secret:}") String secret, @Value("${kubatastay.jwt.secret}") String jwtSecret,
			UserRepository users, MessageSource messages, Clock clock) {
		this.jdbc = jdbc;
		this.environment = environment;
		this.environmentFrom = environmentFrom;
		this.encryptor = Encryptors.delux(secret.isBlank() ? jwtSecret : secret, SALT);
		this.users = users;
		this.messages = messages;
		this.clock = clock;
	}

	Current current() {
		Current loaded = current;
		if (loaded == null) {
			synchronized (this) {
				loaded = current;
				if (loaded == null) {
					loaded = load();
					current = loaded;
				}
			}
		}
		return loaded;
	}

	MailSettingsView view() {
		Current now = current();
		return MailSettingsView.of(now.settings(), now.savedAt());
	}

	/** Takes effect for the next email. */
	synchronized MailSettingsView save(UUID adminId, MailSettingsRequest request) {
		MailSettings settings = settingsFrom(request);
		String password = settings.password() == null ? null : encryptor.encrypt(settings.password());
		jdbc.sql("""
				INSERT INTO mail_settings (id, host, port, security, username, password, from_name, from_address,
				                           updated_at, updated_by)
				VALUES (1, :host, :port, :security, :username, :password, :fromName, :fromAddress, :now, :admin)
				ON CONFLICT (id) DO UPDATE SET host = EXCLUDED.host, port = EXCLUDED.port, security = EXCLUDED.security,
				    username = EXCLUDED.username, password = EXCLUDED.password, from_name = EXCLUDED.from_name,
				    from_address = EXCLUDED.from_address, updated_at = EXCLUDED.updated_at, updated_by = EXCLUDED.updated_by
				""")
			.param("host", settings.host())
			.param("port", settings.port())
			.param("security", settings.security().name())
			.param("username", settings.username())
			.param("password", password)
			.param("fromName", settings.fromName())
			.param("fromAddress", settings.fromAddress())
			.param("now", Timestamp.from(clock.instant()))
			.param("admin", adminId)
			.update();
		current = null;
		log.info("Email settings changed by admin {}: {}:{} ({}), from {}", adminId, settings.host(), settings.port(),
				settings.security(), settings.fromAddress());
		return view();
	}

	/**
	 * Sends one email with these settings, saved or not, and says why it failed.
	 * Unlike EmailSender it waits for the server's answer.
	 */
	void sendTest(UUID adminId, MailSettingsRequest request, String to) {
		MailSettings settings = settingsFrom(request);
		Locale locale = users.findById(adminId).map(u -> Locale.forLanguageTag(u.getLocale())).orElse(Locale.ROOT);
		SimpleMailMessage message = new SimpleMailMessage();
		message.setFrom(settings.from());
		message.setTo(to);
		message.setSubject(messages.getMessage("email.mailTest.subject", null, locale));
		message.setText(messages.getMessage("email.mailTest.body", new Object[] { settings.host() }, locale));
		try {
			senderFor(settings, Map.of()).send(message);
		}
		catch (MailException ex) {
			throw new ApiException(HttpStatus.BAD_GATEWAY, "mail.sendFailed", reason(ex));
		}
	}

	/** The request as settings; an empty password keeps the current one while the username stays the same. */
	private MailSettings settingsFrom(MailSettingsRequest request) {
		String username = request.usernameOrNull();
		String password = null;
		if (username != null) {
			MailSettings now = current().settings();
			boolean typed = request.password() != null && !request.password().isEmpty();
			password = typed ? request.password() : username.equals(now.username()) ? now.password() : null;
		}
		return new MailSettings(request.host().strip(), request.port(), request.security(), username, password,
				request.fromNameOrEmpty(), request.fromAddress().strip());
	}

	private Current load() {
		Optional<Current> saved = jdbc.sql("SELECT * FROM mail_settings WHERE id = 1").query((rs, n) -> {
			MailSettings settings = new MailSettings(rs.getString("host"), rs.getInt("port"),
					Security.valueOf(rs.getString("security")), rs.getString("username"), decrypt(rs.getString("password")),
					rs.getString("from_name"), rs.getString("from_address"));
			return new Current(settings, rs.getTimestamp("updated_at").toInstant(), senderFor(settings, Map.of()));
		}).optional();
		return saved.orElseGet(() -> {
			MailSettings settings = fromEnvironment();
			return new Current(settings, null, senderFor(settings, environment.getProperties()));
		});
	}

	private String decrypt(String password) {
		if (password == null) {
			return null;
		}
		try {
			return encryptor.decrypt(password);
		}
		catch (IllegalStateException | IllegalArgumentException ex) {
			log.error("The saved SMTP password can't be read: kubatastay.settings-secret changed. Enter it again in Admin > Email.");
			return null;
		}
	}

	private MailSettings fromEnvironment() {
		Map<String, String> props = environment.getProperties();
		Security security = environment.getSsl().isEnabled() || "smtps".equals(environment.getProtocol())
				|| "true".equals(props.get("mail.smtp.ssl.enable")) ? Security.SSL
						: "true".equals(props.get("mail.smtp.starttls.enable")) ? Security.STARTTLS : Security.NONE;
		int port = environment.getPort() != null ? environment.getPort() : security == Security.SSL ? 465 : 25;
		String username = environment.getUsername() == null || environment.getUsername().isBlank() ? null
				: environment.getUsername();
		String password = username == null || environment.getPassword() == null || environment.getPassword().isEmpty()
				? null : environment.getPassword();
		String name = "";
		String address = environmentFrom;
		try {
			InternetAddress from = new InternetAddress(environmentFrom, true);
			name = from.getPersonal() == null ? "" : from.getPersonal();
			address = from.getAddress();
		}
		catch (AddressException ex) {
			log.warn("kubatastay.mail-from is not a valid address: {}", environmentFrom);
		}
		return new MailSettings(environment.getHost(), port, security, username, password, name, address);
	}

	private static JavaMailSender senderFor(MailSettings settings, Map<String, String> extra) {
		JavaMailSenderImpl mail = new JavaMailSenderImpl();
		mail.setHost(settings.host());
		mail.setPort(settings.port());
		mail.setDefaultEncoding("UTF-8");
		Properties props = mail.getJavaMailProperties();
		props.putAll(extra);
		props.put("mail.smtp.connectiontimeout", TIMEOUT_MS);
		props.put("mail.smtp.timeout", TIMEOUT_MS);
		props.put("mail.smtp.writetimeout", TIMEOUT_MS);
		if (settings.hasLogin()) {
			mail.setUsername(settings.username());
			mail.setPassword(settings.password());
			props.put("mail.smtp.auth", "true");
		}
		switch (settings.security()) {
			case STARTTLS -> {
				props.put("mail.smtp.starttls.enable", "true");
				props.put("mail.smtp.starttls.required", "true");
				props.put("mail.smtp.ssl.checkserveridentity", "true");
			}
			case SSL -> {
				props.put("mail.smtp.ssl.enable", "true");
				props.put("mail.smtp.ssl.checkserveridentity", "true");
			}
			case NONE -> {
			}
		}
		return mail;
	}

	/** The deepest message, which is usually the server's own answer. */
	private static String reason(Throwable ex) {
		String reason = ex.getMessage();
		for (Throwable cause = ex.getCause(); cause != null; cause = cause.getCause()) {
			if (cause.getMessage() != null && !cause.getMessage().isBlank()) {
				reason = cause.getMessage();
			}
		}
		return reason == null ? ex.getClass().getSimpleName() : reason.strip();
	}

}
