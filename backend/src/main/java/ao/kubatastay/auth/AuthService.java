package ao.kubatastay.auth;

import java.util.EnumSet;
import java.util.Optional;
import java.util.UUID;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ao.kubatastay.common.web.ApiException;
import ao.kubatastay.user.PhoneNumbers;
import ao.kubatastay.user.Role;
import ao.kubatastay.user.User;
import ao.kubatastay.user.UserRepository;

@Service
class AuthService {

	/** Compared against when no account matches, so a miss takes as long as a wrong password. */
	private final String dummyHash;

	private final UserRepository users;

	private final PasswordEncoder passwordEncoder;

	private final TokenService tokens;

	AuthService(UserRepository users, PasswordEncoder passwordEncoder, TokenService tokens) {
		this.users = users;
		this.passwordEncoder = passwordEncoder;
		this.tokens = tokens;
		this.dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
	}

	@Transactional
	AuthResponse register(RegisterRequest request) {
		Role accountType = request.accountType() == null ? Role.GUEST : request.accountType();
		if (accountType == Role.ADMIN) {
			throw ApiException.badRequest("auth.accountType.invalid", "Admin accounts cannot be self-registered");
		}
		String phone = PhoneNumbers.normalize(request.phone())
			.orElseThrow(() -> ApiException.badRequest("auth.phone.invalid", "Phone number is not valid"));
		String email = request.email().trim();
		if (users.existsByEmailIgnoreCase(email)) {
			throw ApiException.conflict("auth.email.taken", "An account with this email already exists");
		}
		if (users.existsByPhone(phone)) {
			throw ApiException.conflict("auth.phone.taken", "An account with this phone number already exists");
		}
		// Every account can book stays; owners and managers also get their own role.
		EnumSet<Role> roles = EnumSet.of(Role.GUEST, accountType);
		User user = users.save(new User(request.fullName().trim(), email, phone,
				passwordEncoder.encode(request.password()), roles));
		return tokens.issue(user);
	}

	@Transactional(readOnly = true)
	AuthResponse login(LoginRequest request) {
		Optional<User> user = findByIdentifier(request.identifier().trim());
		String hash = user.map(User::getPasswordHash).orElse(dummyHash);
		boolean matches = passwordEncoder.matches(request.password(), hash);
		if (user.isEmpty() || !matches) {
			throw ApiException.unauthorized("auth.credentials.invalid", "Email, phone or password is incorrect");
		}
		return tokens.issue(user.get());
	}

	private Optional<User> findByIdentifier(String identifier) {
		if (identifier.contains("@")) {
			return users.findByEmailIgnoreCase(identifier);
		}
		return PhoneNumbers.normalize(identifier).flatMap(users::findByPhone);
	}

}
