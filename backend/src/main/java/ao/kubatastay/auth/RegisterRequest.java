package ao.kubatastay.auth;

import ao.kubatastay.user.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Sign-up. accountType is GUEST, HOST or PROPERTY_MANAGER (defaults to GUEST);
 * ADMIN is refused.
 */
public record RegisterRequest(
		@NotBlank @Size(max = 120) String fullName,
		@NotBlank @Email @Size(max = 254) String email,
		@NotBlank String phone,
		@NotBlank @Size(min = 8, max = 72) String password,
		Role accountType) {
}
