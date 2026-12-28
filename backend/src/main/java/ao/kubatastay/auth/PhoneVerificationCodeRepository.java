package ao.kubatastay.auth;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface PhoneVerificationCodeRepository extends JpaRepository<PhoneVerificationCode, UUID> {

	Optional<PhoneVerificationCode> findFirstByUserIdOrderByCreatedAtDesc(UUID userId);

	List<PhoneVerificationCode> findByUserIdAndCreatedAtAfter(UUID userId, Instant after);

}
