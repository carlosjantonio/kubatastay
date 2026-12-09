package ao.kubatastay.user;

import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Admins are never self-registered. Set ADMIN_EMAIL, ADMIN_PHONE and
 * ADMIN_PASSWORD to create the first admin on startup; an existing account
 * with that email is given the admin role instead.
 */
@Component
class AdminBootstrap implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

	private final UserRepository users;

	private final PasswordEncoder passwordEncoder;

	private final String email;

	private final String phone;

	private final String password;

	AdminBootstrap(UserRepository users, PasswordEncoder passwordEncoder,
			@Value("${kubatastay.admin.email:}") String email, @Value("${kubatastay.admin.phone:}") String phone,
			@Value("${kubatastay.admin.password:}") String password) {
		this.users = users;
		this.passwordEncoder = passwordEncoder;
		this.email = email;
		this.phone = phone;
		this.password = password;
	}

	@Override
	@Transactional
	public void run(ApplicationArguments args) {
		if (email.isBlank()) {
			return;
		}
		users.findByEmailIgnoreCase(email).ifPresentOrElse(user -> {
			if (!user.getRoles().contains(Role.ADMIN)) {
				user.addRole(Role.ADMIN);
				log.info("Granted admin role to {}", email);
			}
		}, () -> {
			String normalizedPhone = PhoneNumbers.normalize(phone)
				.orElseThrow(() -> new IllegalStateException("kubatastay.admin.phone is missing or invalid"));
			if (password.length() < 12) {
				throw new IllegalStateException("kubatastay.admin.password must be at least 12 characters");
			}
			User admin = new User("Admin", email, normalizedPhone, passwordEncoder.encode(password), Set.of(Role.ADMIN));
			// Set up by whoever runs the server, so the phone needs no SMS check.
			admin.markPhoneVerified();
			users.save(admin);
			log.info("Created admin account {}", email);
		});
	}

}
