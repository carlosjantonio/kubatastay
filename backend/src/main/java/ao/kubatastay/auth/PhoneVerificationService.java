package ao.kubatastay.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ao.kubatastay.common.web.ApiException;
import ao.kubatastay.notification.SmsSender;
import ao.kubatastay.user.User;
import ao.kubatastay.user.UserRepository;

/**
 * Six-digit SMS codes: valid 10 minutes, 5 tries, one new code per minute for a number.
 * Someone who changes their number gets its code at once, but an account never
 * gets more than two codes a minute, or it could text endless numbers.
 * Only a hash of the code is stored.
 */
@Service
class PhoneVerificationService {

	static final Duration CODE_TTL = Duration.ofMinutes(10);

	static final Duration RESEND_WAIT = Duration.ofSeconds(60);

	static final int MAX_CODES_PER_WAIT = 2;

	static final int MAX_ATTEMPTS = 5;

	private final SecureRandom random = new SecureRandom();

	private final UserRepository users;

	private final PhoneVerificationCodeRepository codes;

	private final SmsSender sms;

	PhoneVerificationService(UserRepository users, PhoneVerificationCodeRepository codes, SmsSender sms) {
		this.users = users;
		this.codes = codes;
		this.sms = sms;
	}

	@Transactional
	void sendCode(UUID userId) {
		User user = users.findById(userId)
			.orElseThrow(() -> ApiException.unauthorized("auth.user.missing", "Account not found"));
		if (user.isPhoneVerified()) {
			throw ApiException.conflict("auth.phone.alreadyVerified", "Phone number is already verified");
		}
		Instant now = Instant.now();
		List<PhoneVerificationCode> recent = codes.findByUserIdAndCreatedAtAfter(userId, now.minus(RESEND_WAIT));
		if (recent.size() >= MAX_CODES_PER_WAIT
				|| recent.stream().anyMatch(sent -> sent.getPhone().equals(user.getPhone()))) {
			throw ApiException.tooManyRequests("auth.phone.tooSoon", "Wait a minute before asking for a new code");
		}
		String code = "%06d".formatted(random.nextInt(1_000_000));
		codes.save(new PhoneVerificationCode(userId, user.getPhone(), hash(code), now.plus(CODE_TTL)));
		sms.send(user.getPhone(), "Kubata Stay: o seu código de verificação é " + code);
	}

	@Transactional(noRollbackFor = ApiException.class)
	void verify(UUID userId, String code) {
		User user = users.findById(userId)
			.orElseThrow(() -> ApiException.unauthorized("auth.user.missing", "Account not found"));
		if (user.isPhoneVerified()) {
			return;
		}
		Instant now = Instant.now();
		PhoneVerificationCode latest = codes.findFirstByUserIdOrderByCreatedAtDesc(userId)
			.filter(c -> c.isUsable(now, MAX_ATTEMPTS) && c.getPhone().equals(user.getPhone()))
			.orElseThrow(() -> ApiException.badRequest("auth.code.expired", "Code expired; ask for a new one"));
		latest.recordAttempt();
		if (!MessageDigest.isEqual(hash(code.trim()).getBytes(StandardCharsets.US_ASCII),
				latest.getCodeHash().getBytes(StandardCharsets.US_ASCII))) {
			throw ApiException.badRequest("auth.code.invalid", "Code is not correct");
		}
		latest.markUsed(now);
		user.markPhoneVerified();
	}

	private static String hash(String code) {
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256").digest(code.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest);
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
