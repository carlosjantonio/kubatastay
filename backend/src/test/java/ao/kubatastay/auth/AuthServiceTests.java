package ao.kubatastay.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;

import ao.kubatastay.common.web.ApiException;
import ao.kubatastay.user.Role;
import ao.kubatastay.user.User;
import ao.kubatastay.user.UserRepository;
import ao.kubatastay.user.UserResponse;

/** Unit tests with mocks; no database or Spring context. */
@ExtendWith(MockitoExtension.class)
class AuthServiceTests {

	@Mock
	UserRepository users;

	@Mock
	PasswordEncoder passwordEncoder;

	@Mock
	TokenService tokens;

	AuthService service;

	@BeforeEach
	void setUp() {
		when(passwordEncoder.encode(anyString())).thenAnswer(inv -> "hashed:" + inv.getArgument(0));
		service = new AuthService(users, passwordEncoder, tokens);
	}

	private void tokensEchoUser() {
		when(tokens.issue(any())).thenAnswer(inv -> new AuthResponse("token", Instant.now(),
				UserResponse.from(inv.getArgument(0))));
	}

	@Test
	void registerSavesNormalisedPhoneHashedPasswordAndRoles() {
		tokensEchoUser();
		when(users.save(any())).thenAnswer(inv -> inv.getArgument(0));

		AuthResponse response = service.register(
				new RegisterRequest("  Ana Silva ", " ana@example.ao ", "923 456 789", "segredo-forte", Role.HOST));

		ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
		verify(users).save(saved.capture());
		User user = saved.getValue();
		assertThat(user.getFullName()).isEqualTo("Ana Silva");
		assertThat(user.getEmail()).isEqualTo("ana@example.ao");
		assertThat(user.getPhone()).isEqualTo("+244923456789");
		assertThat(user.getPasswordHash()).isEqualTo("hashed:segredo-forte");
		assertThat(user.getRoles()).containsExactlyInAnyOrder(Role.GUEST, Role.HOST);
		assertThat(user.isPhoneVerified()).isFalse();
		assertThat(response.accessToken()).isEqualTo("token");
	}

	@Test
	void registerWithoutAccountTypeMakesAGuest() {
		tokensEchoUser();
		when(users.save(any())).thenAnswer(inv -> inv.getArgument(0));

		AuthResponse response = service
			.register(new RegisterRequest("Ana", "ana@example.ao", "923456789", "segredo-forte", null));

		assertThat(response.user().roles()).containsExactly(Role.GUEST);
	}

	@Test
	void adminCannotSelfRegister() {
		assertThatThrownBy(() -> service
			.register(new RegisterRequest("Ana", "ana@example.ao", "923456789", "segredo-forte", Role.ADMIN)))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
				assertThat(ex.getCode()).isEqualTo("auth.accountType.invalid");
			});
		verify(users, never()).save(any());
	}

	@Test
	void invalidPhoneIsRejected() {
		assertThatThrownBy(() -> service
			.register(new RegisterRequest("Ana", "ana@example.ao", "123", "segredo-forte", Role.GUEST)))
			.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo("auth.phone.invalid"));
	}

	@Test
	void takenEmailIsRejected() {
		when(users.existsByEmailIgnoreCase("ana@example.ao")).thenReturn(true);
		assertThatThrownBy(() -> service
			.register(new RegisterRequest("Ana", "ana@example.ao", "923456789", "segredo-forte", Role.GUEST)))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
				assertThat(ex.getCode()).isEqualTo("auth.email.taken");
			});
	}

	@Test
	void takenPhoneIsRejected() {
		when(users.existsByPhone("+244923456789")).thenReturn(true);
		assertThatThrownBy(() -> service
			.register(new RegisterRequest("Ana", "ana@example.ao", "923456789", "segredo-forte", Role.GUEST)))
			.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo("auth.phone.taken"));
	}

	@Test
	void loginByEmail() {
		tokensEchoUser();
		User ana = new User("Ana", "ana@example.ao", "+244923456789", "stored-hash", Set.of(Role.GUEST));
		when(users.findByEmailIgnoreCase("ANA@example.ao")).thenReturn(Optional.of(ana));
		when(passwordEncoder.matches("segredo-forte", "stored-hash")).thenReturn(true);

		assertThat(service.login(new LoginRequest("ANA@example.ao", "segredo-forte")).user().id())
			.isEqualTo(ana.getId());
	}

	@Test
	void loginByLocalPhoneNumber() {
		tokensEchoUser();
		User ana = new User("Ana", "ana@example.ao", "+244923456789", "stored-hash", Set.of(Role.GUEST));
		when(users.findByPhone("+244923456789")).thenReturn(Optional.of(ana));
		when(passwordEncoder.matches("segredo-forte", "stored-hash")).thenReturn(true);

		assertThat(service.login(new LoginRequest("923 456 789", "segredo-forte")).user().phone())
			.isEqualTo("+244923456789");
	}

	@Test
	void wrongPasswordIsRejected() {
		User ana = new User("Ana", "ana@example.ao", "+244923456789", "stored-hash", Set.of(Role.GUEST));
		when(users.findByEmailIgnoreCase("ana@example.ao")).thenReturn(Optional.of(ana));
		when(passwordEncoder.matches("errado", "stored-hash")).thenReturn(false);

		assertThatThrownBy(() -> service.login(new LoginRequest("ana@example.ao", "errado")))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
				assertThat(ex.getCode()).isEqualTo("auth.credentials.invalid");
			});
		verify(tokens, never()).issue(any());
	}

	@Test
	void unknownUserGetsTheSameErrorAndStillChecksAPassword() {
		when(users.findByEmailIgnoreCase("nobody@example.ao")).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.login(new LoginRequest("nobody@example.ao", "qualquer")))
			.isInstanceOfSatisfying(ApiException.class,
					ex -> assertThat(ex.getCode()).isEqualTo("auth.credentials.invalid"));
		// The dummy hash comparison keeps response time the same as for a wrong password.
		verify(passwordEncoder).matches(eq("qualquer"), anyString());
	}

}
