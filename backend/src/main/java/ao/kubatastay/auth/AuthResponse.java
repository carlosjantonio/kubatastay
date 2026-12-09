package ao.kubatastay.auth;

import java.time.Instant;

import ao.kubatastay.user.UserResponse;

public record AuthResponse(String accessToken, Instant expiresAt, UserResponse user) {
}
