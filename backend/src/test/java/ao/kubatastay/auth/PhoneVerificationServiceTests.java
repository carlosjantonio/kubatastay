package ao.kubatastay.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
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

import ao.kubatastay.common.web.ApiException;
import ao.kubatastay.notification.SmsSender;
import ao.kubatastay.user.Role;
import ao.kubatastay.user.User;
import ao.kubatastay.user.UserRepository;

/** Unit tests with mocks; no database or Spring context. */
@ExtendWith(MockitoExtension.class)
class PhoneVerificationServiceTests {

	@Mock
	UserRepository users;

	@Mock
	PhoneVerificationCodeRepository codes;

	@Mock
	SmsSender sms;

	PhoneVerificationService service;

	User ana;

	@BeforeEach
	void setUp() {
		service = new PhoneVerificationService(users, codes, sms);
		ana = new User("Ana", "ana@example.ao", "+244923456789", "hash", Set.of(Role.GUEST));
		when(users.findById(ana.getId())).thenReturn(Optional.of(ana));
	}

	/** Sends a code and returns it as the SMS carried it, with the record that was saved. */
	private String sendAndCapture(ArgumentCaptor<PhoneVerificationCode> saved) {
		when(codes.findFirstByUserIdOrderByCreatedAtDesc(ana.getId())).thenReturn(Optional.empty());
		service.sendCode(ana.getId());
		ArgumentCaptor<String> message = ArgumentCaptor.forClass(String.class);
		verify(sms).send(org.mockito.ArgumentMatchers.eq("+244923456789"), message.capture());
		verify(codes).save(saved.capture());
		return message.getValue().replaceAll("\\D", "");
	}

	@Test
	void sendCodeTextsSixDigitsAndStoresOnlyAHash() {
		ArgumentCaptor<PhoneVerificationCode> saved = ArgumentCaptor.forClass(PhoneVerificationCode.class);
		String code = sendAndCapture(saved);

		assertThat(code).hasSize(6);
		assertThat(saved.getValue().getCodeHash()).hasSize(64).doesNotContain(code);
		assertThat(saved.getValue().getPhone()).isEqualTo("+244923456789");
	}

	@Test
	void secondCodeWithinAMinuteIsRefused() {
		var recent = new PhoneVerificationCode(ana.getId(), ana.getPhone(), "x".repeat(64), Instant.now().plusSeconds(600));
		when(codes.findFirstByUserIdOrderByCreatedAtDesc(ana.getId())).thenReturn(Optional.of(recent));

		assertThatThrownBy(() -> service.sendCode(ana.getId())).isInstanceOfSatisfying(ApiException.class, ex -> {
			assertThat(ex.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
			assertThat(ex.getCode()).isEqualTo("auth.phone.tooSoon");
		});
		verify(sms, never()).send(anyString(), anyString());
	}

	@Test
	void verifiedPhoneGetsNoNewCode() {
		ana.markPhoneVerified();
		assertThatThrownBy(() -> service.sendCode(ana.getId())).isInstanceOfSatisfying(ApiException.class,
				ex -> assertThat(ex.getCode()).isEqualTo("auth.phone.alreadyVerified"));
		verify(sms, never()).send(anyString(), anyString());
	}

	@Test
	void rightCodeVerifiesThePhone() {
		ArgumentCaptor<PhoneVerificationCode> saved = ArgumentCaptor.forClass(PhoneVerificationCode.class);
		String code = sendAndCapture(saved);
		when(codes.findFirstByUserIdOrderByCreatedAtDesc(ana.getId())).thenReturn(Optional.of(saved.getValue()));

		service.verify(ana.getId(), code);

		assertThat(ana.isPhoneVerified()).isTrue();
	}

	@Test
	void wrongCodeIsRejectedAndCountsAsATry() {
		ArgumentCaptor<PhoneVerificationCode> saved = ArgumentCaptor.forClass(PhoneVerificationCode.class);
		String code = sendAndCapture(saved);
		String wrong = code.equals("000000") ? "111111" : "000000";
		when(codes.findFirstByUserIdOrderByCreatedAtDesc(ana.getId())).thenReturn(Optional.of(saved.getValue()));

		for (int i = 0; i < PhoneVerificationService.MAX_ATTEMPTS; i++) {
			assertThatThrownBy(() -> service.verify(ana.getId(), wrong)).isInstanceOfSatisfying(ApiException.class,
					ex -> assertThat(ex.getCode()).isEqualTo("auth.code.invalid"));
		}
		// Out of tries: even the right code no longer works.
		assertThatThrownBy(() -> service.verify(ana.getId(), code)).isInstanceOfSatisfying(ApiException.class,
				ex -> assertThat(ex.getCode()).isEqualTo("auth.code.expired"));
		assertThat(ana.isPhoneVerified()).isFalse();
	}

	@Test
	void expiredCodeIsRejected() {
		var expired = new PhoneVerificationCode(ana.getId(), ana.getPhone(), "x".repeat(64), Instant.now().minusSeconds(1));
		when(codes.findFirstByUserIdOrderByCreatedAtDesc(ana.getId())).thenReturn(Optional.of(expired));

		assertThatThrownBy(() -> service.verify(ana.getId(), "123456")).isInstanceOfSatisfying(ApiException.class,
				ex -> assertThat(ex.getCode()).isEqualTo("auth.code.expired"));
	}

	@Test
	void codeSentToAnOldPhoneNumberDoesNotCount() {
		var forOldPhone = new PhoneVerificationCode(ana.getId(), "+244911111111", "x".repeat(64),
				Instant.now().plusSeconds(600));
		when(codes.findFirstByUserIdOrderByCreatedAtDesc(ana.getId())).thenReturn(Optional.of(forOldPhone));

		assertThatThrownBy(() -> service.verify(ana.getId(), "123456")).isInstanceOf(ApiException.class);
		verify(codes, never()).save(any());
	}

}
