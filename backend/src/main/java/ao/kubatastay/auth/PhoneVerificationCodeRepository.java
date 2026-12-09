package ao.kubatastay.auth;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface PhoneVerificationCodeRepository extends JpaRepository<PhoneVerificationCode, UUID> {

	Optional<PhoneVerificationCode> findFirstByUserIdOrderByCreatedAtDesc(UUID userId);

}
