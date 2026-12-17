package ao.kubatastay.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;

import ao.kubatastay.common.web.ApiException;
import ao.kubatastay.notification.Notices;
import ao.kubatastay.property.HostVerifications;
import ao.kubatastay.user.Role;
import ao.kubatastay.user.User;
import ao.kubatastay.user.UserRepository;
import ao.kubatastay.user.UserResponse;

/** Unit tests with mocks; no database or Spring context. */
@ExtendWith(MockitoExtension.class)
class AccountServiceTests {

	@Mock
	UserRepository users;

	@Mock
	PasswordEncoder passwordEncoder;

	@Mock
	HostVerifications verifications;

	@Mock
	Notices notices;

	AccountService service;

	User ana;

	@BeforeEach
	void setUp() {
		service = new AccountService(users, passwordEncoder, verifications, notices);
		ana = new User("Ana Silva", "ana@example.ao", "+244923000001", "hash", Set.of(Role.GUEST, Role.HOST));
		ana.markPhoneVerified();
		lenient().when(users.findById(ana.getId())).thenReturn(Optional.of(ana));
		lenient().when(passwordEncoder.matches("certa-certa", "hash")).thenReturn(true);
		lenient().when(passwordEncoder.encode(anyString())).thenAnswer(inv -> "hashed:" + inv.getArgument(0));
	}

	@Test
	void profileChangesNameAndEmailLanguage() {
		UserResponse response = service.updateProfile(ana.getId(), new ProfileRequest("  Ana Maria Silva ", "en"));

		assertThat(response.fullName()).isEqualTo("Ana Maria Silva");
		assertThat(response.locale()).isEqualTo("en");
		assertThat(ana.getFullName()).isEqualTo("Ana Maria Silva");
	}

	@Test
	void aVerifiedOwnerCannotChangeTheirNameButCanChangeTheLanguage() {
		when(verifications.isVerified(ana.getId())).thenReturn(true);

		assertThatThrownBy(() -> service.updateProfile(ana.getId(), new ProfileRequest("Outra Pessoa", "pt-AO")))
			.isInstanceOfSatisfying(ApiException.class, e -> {
				assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT);
				assertThat(e.getCode()).isEqualTo("account.name.locked");
			});
		assertThat(ana.getFullName()).isEqualTo("Ana Silva");

		assertThat(service.updateProfile(ana.getId(), new ProfileRequest("Ana Silva", "en")).locale()).isEqualTo("en");
	}

	@Test
	void emailChangeNeedsTheCurrentPassword() {
		assertThatThrownBy(() -> service.changeEmail(ana.getId(), new ChangeEmailRequest("nova@example.ao", "errada")))
			.isInstanceOfSatisfying(ApiException.class,
					e -> assertThat(e.getCode()).isEqualTo("account.password.wrong"));
		assertThat(ana.getEmail()).isEqualTo("ana@example.ao");
		verify(notices, never()).sendTo(any(), any(), any(), any(), any());
	}

	@Test
	void emailChangeWarnsTheOldAddress() {
		when(users.findByEmailIgnoreCase("nova@example.ao")).thenReturn(Optional.empty());

		UserResponse response = service.changeEmail(ana.getId(), new ChangeEmailRequest(" nova@example.ao ", "certa-certa"));

		assertThat(response.email()).isEqualTo("nova@example.ao");
		verify(notices).sendTo("ana@example.ao", ana.getId(), "account.emailChanged", "/account", "nova@example.ao");
	}

	@Test
	void emailOfAnotherAccountIsTaken() {
		User other = new User("Bia", "bia@example.ao", "+244923000002", "x", Set.of(Role.GUEST));
		when(users.findByEmailIgnoreCase("BIA@example.ao")).thenReturn(Optional.of(other));

		assertThatThrownBy(() -> service.changeEmail(ana.getId(), new ChangeEmailRequest("BIA@example.ao", "certa-certa")))
			.isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getCode()).isEqualTo("auth.email.taken"));
	}

	@Test
	void changingOnlyTheCaseOfOnesOwnEmailIsAllowed() {
		when(users.findByEmailIgnoreCase("Ana@Example.ao")).thenReturn(Optional.of(ana));

		assertThat(service.changeEmail(ana.getId(), new ChangeEmailRequest("Ana@Example.ao", "certa-certa")).email())
			.isEqualTo("Ana@Example.ao");
	}

	@Test
	void newPhoneIsNormalisedAndMustBeVerifiedAgain() {
		when(users.findByPhone("+244923000009")).thenReturn(Optional.empty());

		UserResponse response = service.changePhone(ana.getId(), new ChangePhoneRequest("923 000 009", "certa-certa"));

		assertThat(response.phone()).isEqualTo("+244923000009");
		assertThat(response.phoneVerified()).isFalse();
		verify(notices).send(ana.getId(), "account.phoneChanged", "/account", "+244923000009");
	}

	@Test
	void samePhoneKeepsItVerified() {
		UserResponse response = service.changePhone(ana.getId(), new ChangePhoneRequest("+244 923 000 001", "certa-certa"));

		assertThat(response.phoneVerified()).isTrue();
		verify(notices, never()).send(any(), any(), any(), any());
	}

	@Test
	void phoneOfAnotherAccountIsTakenAndBadNumbersAreRefused() {
		User other = new User("Bia", "bia@example.ao", "+244923000002", "x", Set.of(Role.GUEST));
		when(users.findByPhone("+244923000002")).thenReturn(Optional.of(other));

		assertThatThrownBy(() -> service.changePhone(ana.getId(), new ChangePhoneRequest("923000002", "certa-certa")))
			.isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getCode()).isEqualTo("auth.phone.taken"));
		assertThatThrownBy(() -> service.changePhone(ana.getId(), new ChangePhoneRequest("12", "certa-certa")))
			.isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getCode()).isEqualTo("auth.phone.invalid"));
		assertThat(ana.isPhoneVerified()).isTrue();
	}

	@Test
	void passwordChangeStoresTheNewHashAndSendsANotice() {
		service.changePassword(ana.getId(), new ChangePasswordRequest("certa-certa", "nova-segura"));

		assertThat(ana.getPasswordHash()).isEqualTo("hashed:nova-segura");
		verify(notices).send(eq(ana.getId()), eq("account.passwordChanged"), eq("/account"));
	}

	@Test
	void passwordChangeWithAWrongCurrentPasswordChangesNothing() {
		assertThatThrownBy(() -> service.changePassword(ana.getId(), new ChangePasswordRequest("errada", "nova-segura")))
			.isInstanceOfSatisfying(ApiException.class, e -> {
				assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
				assertThat(e.getCode()).isEqualTo("account.password.wrong");
			});
		assertThat(ana.getPasswordHash()).isEqualTo("hash");
	}

	@Test
	void adminsNeedTwelveCharacters() {
		User admin = new User("Admin", "admin@example.ao", "+244923000003", "hash", Set.of(Role.ADMIN));
		when(users.findById(admin.getId())).thenReturn(Optional.of(admin));

		assertThatThrownBy(() -> service.changePassword(admin.getId(), new ChangePasswordRequest("certa-certa", "onze-chars!")))
			.isInstanceOfSatisfying(ApiException.class,
					e -> assertThat(e.getCode()).isEqualTo("account.password.tooShortForAdmin"));

		service.changePassword(admin.getId(), new ChangePasswordRequest("certa-certa", "doze-chars!!"));
		assertThat(admin.getPasswordHash()).isEqualTo("hashed:doze-chars!!");
	}

}
