package ao.kubatastay.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import ao.kubatastay.TestcontainersConfiguration;
import ao.kubatastay.notification.SmsSender;

/** Needs Docker: runs against PostgreSQL 18 in Testcontainers. */
@Tag("db")
@SpringBootTest
@AutoConfigureMockMvc
@Import({ TestcontainersConfiguration.class, AuthFlowTests.CapturingSms.class })
class AuthFlowTests {

	private static final AtomicInteger counter = new AtomicInteger(100_000);

	private static final Pattern TOKEN = Pattern.compile("\"accessToken\":\"([^\"]+)\"");

	@Autowired
	MockMvc mvc;

	@Autowired
	CapturingSms sms;

	String email;

	String phone;

	@BeforeEach
	void uniqueUser() {
		int n = counter.incrementAndGet();
		email = "user" + n + "@example.ao";
		phone = "923" + n;
		sms.messages.clear();
	}

	@Test
	void guestRegistersLogsInWithEmailOrPhoneAndReadsProfile() throws Exception {
		String token = register("GUEST");

		mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + token))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.email").value(email))
			.andExpect(jsonPath("$.phone").value("+244" + phone))
			.andExpect(jsonPath("$.phoneVerified").value(false))
			.andExpect(jsonPath("$.roles[0]").value("GUEST"));

		login(email.toUpperCase(), "segredo-forte").andExpect(status().isOk());
		login("+244 " + phone, "segredo-forte").andExpect(status().isOk());
	}

	@Test
	void hostGetsGuestAndHostRoles() throws Exception {
		register("HOST");
		login(email, "segredo-forte").andExpect(status().isOk())
			.andExpect(jsonPath("$.user.roles.length()").value(2));
	}

	@Test
	void adminCannotBeSelfRegistered() throws Exception {
		mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(body("ADMIN")))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("auth.accountType.invalid"));
	}

	@Test
	void duplicateEmailIsRejected() throws Exception {
		register("GUEST");
		phone = "923" + counter.incrementAndGet();
		mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(body("GUEST")))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("auth.email.taken"));
	}

	@Test
	void wrongPasswordAndUnknownUserGetTheSameAnswer() throws Exception {
		register("GUEST");
		login(email, "errado-errado").andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("auth.credentials.invalid"));
		login("nobody@example.ao", "errado-errado").andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("auth.credentials.invalid"));
	}

	@Test
	void invalidFieldsAreReported() throws Exception {
		mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
			.content("{\"fullName\":\"\",\"email\":\"not-an-email\",\"phone\":\"1\",\"password\":\"short\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("validation.failed"))
			.andExpect(jsonPath("$.fields.email").exists())
			.andExpect(jsonPath("$.fields.password").exists());
	}

	@Test
	void protectedEndpointsNeedAToken() throws Exception {
		mvc.perform(get("/api/v1/me")).andExpect(status().isUnauthorized());
		mvc.perform(get("/api/v1/me").header("Authorization", "Bearer not-a-jwt")).andExpect(status().isUnauthorized());
	}

	@Test
	void guestVerifiesPhoneWithSmsCode() throws Exception {
		String token = register("GUEST");

		mvc.perform(post("/api/v1/me/phone/send-code").header("Authorization", "Bearer " + token))
			.andExpect(status().isAccepted());
		assertThat(sms.messages).hasSize(1);
		String code = sms.lastCode();

		mvc.perform(post("/api/v1/me/phone/send-code").header("Authorization", "Bearer " + token))
			.andExpect(status().isTooManyRequests());

		String wrong = code.equals("000000") ? "111111" : "000000";
		verify(token, wrong).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("auth.code.invalid"));
		verify(token, code).andExpect(status().isNoContent());

		mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + token))
			.andExpect(jsonPath("$.phoneVerified").value(true));
	}

	@Test
	void codeStopsWorkingAfterFiveWrongTries() throws Exception {
		String token = register("GUEST");
		mvc.perform(post("/api/v1/me/phone/send-code").header("Authorization", "Bearer " + token));
		String code = sms.lastCode();
		String wrong = code.equals("000000") ? "111111" : "000000";
		for (int i = 0; i < PhoneVerificationService.MAX_ATTEMPTS; i++) {
			verify(token, wrong).andExpect(status().isBadRequest());
		}
		verify(token, code).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("auth.code.expired"));
	}

	@Test
	void userChangesPasswordEmailAndPhone() throws Exception {
		String token = register("GUEST");
		String newEmail = "new" + email;
		String newPhone = "923" + counter.incrementAndGet();

		account(token, "password", "{\"currentPassword\":\"segredo-forte\",\"newPassword\":\"segredo-novo\"}")
			.andExpect(status().isNoContent());
		login(email, "segredo-forte").andExpect(status().isUnauthorized());
		login(email, "segredo-novo").andExpect(status().isOk());

		account(token, "email", "{\"email\":\"%s\",\"currentPassword\":\"segredo-novo\"}".formatted(newEmail))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.email").value(newEmail));
		login(email, "segredo-novo").andExpect(status().isUnauthorized());
		login(newEmail, "segredo-novo").andExpect(status().isOk());

		account(token, "phone", "{\"phone\":\"%s\",\"currentPassword\":\"segredo-novo\"}".formatted(newPhone))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.phone").value("+244" + newPhone))
			.andExpect(jsonPath("$.phoneVerified").value(false));
		login(newPhone, "segredo-novo").andExpect(status().isOk());

		// Someone else can't take the new email.
		email = "other" + email;
		phone = "923" + counter.incrementAndGet();
		String other = register("GUEST");
		account(other, "email", "{\"email\":\"%s\",\"currentPassword\":\"segredo-forte\"}".formatted(newEmail.toUpperCase()))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("auth.email.taken"));
	}

	@Test
	void aNewNumberGetsItsCodeAtOnceButSwitchingNumbersDoesNotGiveEndlessMessages() throws Exception {
		String token = register("GUEST");
		sendCode(token).andExpect(status().isAccepted());

		changePhone(token);
		sendCode(token).andExpect(status().isAccepted());
		String code = sms.lastCode();
		sendCode(token).andExpect(status().isTooManyRequests());

		verify(token, code).andExpect(status().isNoContent());
		changePhone(token);
		sendCode(token).andExpect(status().isTooManyRequests())
			.andExpect(jsonPath("$.code").value("auth.phone.tooSoon"));
		assertThat(sms.messages).hasSize(2);
	}

	private void changePhone(String token) throws Exception {
		account(token, "phone", "{\"phone\":\"923%d\",\"currentPassword\":\"segredo-forte\"}"
			.formatted(counter.incrementAndGet())).andExpect(status().isOk());
	}

	private org.springframework.test.web.servlet.ResultActions sendCode(String token) throws Exception {
		return mvc.perform(post("/api/v1/me/phone/send-code").header("Authorization", "Bearer " + token));
	}

	private String register(String accountType) throws Exception {
		String response = mvc
			.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(body(accountType)))
			.andExpect(status().isCreated())
			.andReturn()
			.getResponse()
			.getContentAsString();
		Matcher m = TOKEN.matcher(response);
		assertThat(m.find()).isTrue();
		return m.group(1);
	}

	private org.springframework.test.web.servlet.ResultActions login(String identifier, String password)
			throws Exception {
		return mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
			.content("{\"identifier\":\"%s\",\"password\":\"%s\"}".formatted(identifier, password)));
	}

	private org.springframework.test.web.servlet.ResultActions account(String token, String what, String json)
			throws Exception {
		return mvc.perform(put("/api/v1/me/" + what).header("Authorization", "Bearer " + token)
			.contentType(MediaType.APPLICATION_JSON)
			.content(json));
	}

	private org.springframework.test.web.servlet.ResultActions verify(String token, String code) throws Exception {
		return mvc.perform(post("/api/v1/me/phone/verify").header("Authorization", "Bearer " + token)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"code\":\"%s\"}".formatted(code)));
	}

	private String body(String accountType) {
		return """
				{"fullName":"Ana Silva","email":"%s","phone":"%s","password":"segredo-forte","accountType":"%s"}
				""".formatted(email, phone, accountType);
	}

	/** Registered as the SmsSender bean, replacing the logging one. */
	@TestConfiguration
	static class CapturingSms implements SmsSender {

		final List<String> messages = new ArrayList<>();

		@Override
		public void send(String phone, String message) {
			messages.add(message);
		}

		String lastCode() {
			Matcher m = Pattern.compile("(\\d{6})").matcher(messages.getLast());
			assertThat(m.find()).isTrue();
			return m.group(1);
		}

	}

}
