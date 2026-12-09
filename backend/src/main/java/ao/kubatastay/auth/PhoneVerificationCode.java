package ao.kubatastay.auth;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "phone_verification_codes")
class PhoneVerificationCode {

	@Id
	private UUID id;

	@Column(name = "user_id", nullable = false)
	private UUID userId;

	@Column(nullable = false)
	private String phone;

	@Column(name = "code_hash", nullable = false)
	private String codeHash;

	@Column(nullable = false)
	private int attempts;

	@Column(name = "expires_at", nullable = false)
	private Instant expiresAt;

	@Column(name = "used_at")
	private Instant usedAt;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	protected PhoneVerificationCode() {
	}

	PhoneVerificationCode(UUID userId, String phone, String codeHash, Instant expiresAt) {
		this.id = UUID.randomUUID();
		this.userId = userId;
		this.phone = phone;
		this.codeHash = codeHash;
		this.expiresAt = expiresAt;
		this.createdAt = Instant.now();
	}

	boolean isUsable(Instant now, int maxAttempts) {
		return usedAt == null && now.isBefore(expiresAt) && attempts < maxAttempts;
	}

	void recordAttempt() {
		attempts++;
	}

	void markUsed(Instant now) {
		usedAt = now;
	}

	String getPhone() {
		return phone;
	}

	String getCodeHash() {
		return codeHash;
	}

	Instant getCreatedAt() {
		return createdAt;
	}

}
