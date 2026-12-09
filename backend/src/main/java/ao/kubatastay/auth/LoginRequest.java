package ao.kubatastay.auth;

import jakarta.validation.constraints.NotBlank;

/** identifier is the account's email or phone number. */
public record LoginRequest(@NotBlank String identifier, @NotBlank String password) {
}
