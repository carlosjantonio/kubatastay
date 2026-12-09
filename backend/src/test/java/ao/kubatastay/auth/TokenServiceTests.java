package ao.kubatastay.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Set;

import javax.crypto.spec.SecretKeySpec;

import com.nimbusds.jose.jwk.source.ImmutableSecret;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import ao.kubatastay.user.Role;
import ao.kubatastay.user.User;

/** Issues a real token and decodes it; no database or Spring context. */
class TokenServiceTests {

	private static SecretKeySpec key(String secret) {
		return new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
	}

	private final SecretKeySpec key = key("test-secret-0123456789abcdef-0123456789");

	private final TokenService tokens = new TokenService(new NimbusJwtEncoder(new ImmutableSecret<>(key)),
			Duration.ofDays(7));

	@Test
	void tokenCarriesUserIdRolesAndExpiry() {
		User host = new User("Ana", "ana@example.ao", "+244923456789", "hash", Set.of(Role.GUEST, Role.HOST));

		AuthResponse response = tokens.issue(host);
		Jwt jwt = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build()
			.decode(response.accessToken());

		assertThat(jwt.getSubject()).isEqualTo(host.getId().toString());
		assertThat(jwt.getClaimAsStringList("roles")).containsExactly("GUEST", "HOST");
		assertThat(jwt.getExpiresAt()).isEqualTo(response.expiresAt());
		assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofDays(7));
		assertThat(response.user().email()).isEqualTo("ana@example.ao");
	}

	@Test
	void tokenSignedWithAnotherSecretIsRejected() {
		User ana = new User("Ana", "ana@example.ao", "+244923456789", "hash", Set.of(Role.GUEST));
		String token = tokens.issue(ana).accessToken();

		var otherDecoder = NimbusJwtDecoder.withSecretKey(key("another-secret-0123456789abcdef-012345"))
			.macAlgorithm(MacAlgorithm.HS256).build();
		assertThatThrownBy(() -> otherDecoder.decode(token)).isInstanceOf(JwtException.class);
	}

}
