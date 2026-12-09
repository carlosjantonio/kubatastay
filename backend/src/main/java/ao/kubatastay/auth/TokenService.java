package ao.kubatastay.auth;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import ao.kubatastay.user.User;
import ao.kubatastay.user.UserResponse;

@Service
class TokenService {

	private final JwtEncoder encoder;

	private final Duration ttl;

	TokenService(JwtEncoder encoder, @Value("${kubatastay.jwt.ttl}") Duration ttl) {
		this.encoder = encoder;
		this.ttl = ttl;
	}

	AuthResponse issue(User user) {
		// JWT times have whole-second precision; keep expiresAt in the response identical to the token.
		Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
		Instant expiresAt = now.plus(ttl);
		JwtClaimsSet claims = JwtClaimsSet.builder()
			.issuer("kubatastay")
			.subject(user.getId().toString())
			.issuedAt(now)
			.expiresAt(expiresAt)
			.claim("roles", user.getRoles().stream().map(Enum::name).sorted().toList())
			.build();
		JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
		String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
		return new AuthResponse(token, expiresAt, UserResponse.from(user));
	}

}
