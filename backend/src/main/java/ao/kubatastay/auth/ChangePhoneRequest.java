package ao.kubatastay.auth;

import jakarta.validation.constraints.NotBlank;

public record ChangePhoneRequest(
		@NotBlank String phone,
		@NotBlank String currentPassword) {
}
