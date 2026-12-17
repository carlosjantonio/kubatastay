package ao.kubatastay.auth;

import java.util.UUID;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ao.kubatastay.common.web.ApiException;
import ao.kubatastay.notification.Notices;
import ao.kubatastay.property.HostVerifications;
import ao.kubatastay.user.PhoneNumbers;
import ao.kubatastay.user.Role;
import ao.kubatastay.user.User;
import ao.kubatastay.user.UserRepository;
import ao.kubatastay.user.UserResponse;

/**
 * Changes to one's own account. Email, phone and password need the current
 * password, and each change is confirmed by email.
 */
@Service
class AccountService {

	static final int ADMIN_MIN_PASSWORD = 12;

	private final UserRepository users;

	private final PasswordEncoder passwordEncoder;

	private final HostVerifications verifications;

	private final Notices notices;

	AccountService(UserRepository users, PasswordEncoder passwordEncoder, HostVerifications verifications,
			Notices notices) {
		this.users = users;
		this.passwordEncoder = passwordEncoder;
		this.verifications = verifications;
		this.notices = notices;
	}

	@Transactional
	UserResponse updateProfile(UUID userId, ProfileRequest request) {
		User user = load(userId);
		String fullName = request.fullName().trim();
		if (!fullName.equals(user.getFullName())) {
			// An admin checked this name against an ID document; changing it is up to them.
			if (verifications.isVerified(userId)) {
				throw ApiException.conflict("account.name.locked",
						"Your name was checked against your ID; ask an admin to change it");
			}
			user.changeFullName(fullName);
		}
		user.changeLocale(request.locale());
		return UserResponse.from(user);
	}

	@Transactional
	UserResponse changeEmail(UUID userId, ChangeEmailRequest request) {
		User user = load(userId);
		checkPassword(user, request.currentPassword());
		String email = request.email().trim();
		if (email.equals(user.getEmail())) {
			return UserResponse.from(user);
		}
		users.findByEmailIgnoreCase(email).filter(other -> !other.getId().equals(userId)).ifPresent(other -> {
			throw ApiException.conflict("auth.email.taken", "An account with this email already exists");
		});
		String oldEmail = user.getEmail();
		user.changeEmail(email);
		// To the old address, so a stolen password can't quietly take over the account.
		notices.sendTo(oldEmail, userId, "account.emailChanged", "/account", email);
		return UserResponse.from(user);
	}

	@Transactional
	UserResponse changePhone(UUID userId, ChangePhoneRequest request) {
		User user = load(userId);
		checkPassword(user, request.currentPassword());
		String phone = PhoneNumbers.normalize(request.phone())
			.orElseThrow(() -> ApiException.badRequest("auth.phone.invalid", "Phone number is not valid"));
		if (phone.equals(user.getPhone())) {
			return UserResponse.from(user);
		}
		users.findByPhone(phone).filter(other -> !other.getId().equals(userId)).ifPresent(other -> {
			throw ApiException.conflict("auth.phone.taken", "An account with this phone number already exists");
		});
		user.changePhone(phone);
		notices.send(userId, "account.phoneChanged", "/account", phone);
		return UserResponse.from(user);
	}

	@Transactional
	void changePassword(UUID userId, ChangePasswordRequest request) {
		User user = load(userId);
		checkPassword(user, request.currentPassword());
		if (user.getRoles().contains(Role.ADMIN) && request.newPassword().length() < ADMIN_MIN_PASSWORD) {
			throw ApiException.badRequest("account.password.tooShortForAdmin",
					"Admin passwords need at least 12 characters");
		}
		user.changePasswordHash(passwordEncoder.encode(request.newPassword()));
		notices.send(userId, "account.passwordChanged", "/account");
	}

	private User load(UUID userId) {
		return users.findById(userId)
			.orElseThrow(() -> ApiException.unauthorized("auth.user.missing", "Account not found"));
	}

	private void checkPassword(User user, String password) {
		if (!passwordEncoder.matches(password, user.getPasswordHash())) {
			throw ApiException.badRequest("account.password.wrong", "Your current password is not correct");
		}
	}

}
