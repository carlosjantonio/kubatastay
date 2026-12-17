package ao.kubatastay.auth;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import ao.kubatastay.admin.AdminRepository;
import ao.kubatastay.dispute.DisputeService;
import ao.kubatastay.verification.VerificationService;
import ao.kubatastay.availability.CalendarService;
import ao.kubatastay.booking.BookingService;
import ao.kubatastay.common.config.SecurityConfig;
import ao.kubatastay.messaging.MessagingService;
import ao.kubatastay.notification.MailSettingsService;
import ao.kubatastay.notification.Notices;
import ao.kubatastay.notification.SmsSender;
import ao.kubatastay.property.PropertyService;
import ao.kubatastay.review.ReviewService;
import ao.kubatastay.search.SearchService;
import ao.kubatastay.subscription.SubscriptionResponse;
import ao.kubatastay.subscription.SubscriptionResponse.Status;
import ao.kubatastay.subscription.SubscriptionResponse.Usage;
import ao.kubatastay.subscription.SubscriptionService;
import ao.kubatastay.user.Role;
import ao.kubatastay.user.User;
import ao.kubatastay.user.UserRepository;

/**
 * Web layer only: controllers, JSON, validation, error format and security
 * rules. Real services, mocked repositories and SMS. No database.
 */
@WebMvcTest(properties = { "kubatastay.jwt.secret=test-secret-0123456789abcdef-0123456789",
		"kubatastay.jwt.ttl=7d", "kubatastay.frontend-url=http://localhost:5173" })
@Import({ SecurityConfig.class, AuthService.class, TokenService.class, PhoneVerificationService.class,
		AccountService.class })
class ApiWebLayerTests {

	private static final String REGISTER_JSON = """
			{"fullName":"Ana Silva","email":"ana@example.ao","phone":"923456789","password":"segredo-forte","accountType":"HOST"}
			""";

	@Autowired
	MockMvc mvc;

	@MockitoBean
	UserRepository users;

	@MockitoBean
	PhoneVerificationCodeRepository codes;

	@MockitoBean
	SmsSender sms;

	/** Not used here; Admin > Email's controller is in the same web slice. */
	@MockitoBean
	MailSettingsService mailSettings;

	/** Not used here; the booking, calendar, listing, messaging, review, search and subscription controllers in the same web slice need these. */
	@MockitoBean
	CalendarService calendarService;

	@MockitoBean
	PropertyService propertyService;

	@MockitoBean
	SearchService searchService;

	@MockitoBean
	BookingService bookingService;

	@MockitoBean
	MessagingService messagingService;

	@MockitoBean
	ReviewService reviewService;

	@MockitoBean
	SubscriptionService subscriptionService;

	@MockitoBean
	VerificationService verificationService;

	@MockitoBean
	DisputeService disputeService;

	@MockitoBean
	AdminRepository adminRepository;

	@MockitoBean
	Notices notices;

	@Test
	void pingIsPublic() throws Exception {
		mvc.perform(get("/api/v1/public/ping"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("ok"));
	}

	@Test
	void registerReturnsATokenAndTheUser() throws Exception {
		when(users.save(any())).thenAnswer(inv -> inv.getArgument(0));

		mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(REGISTER_JSON))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.accessToken").isString())
			.andExpect(jsonPath("$.expiresAt").exists())
			.andExpect(jsonPath("$.user.phone").value("+244923456789"))
			.andExpect(jsonPath("$.user.roles.length()").value(2))
			.andExpect(jsonPath("$.user.passwordHash").doesNotExist());
	}

	@Test
	void validationErrorsListTheBadFields() throws Exception {
		mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
			.content("{\"fullName\":\"\",\"email\":\"x\",\"phone\":\"\",\"password\":\"123\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(header().string("Content-Type", MediaType.APPLICATION_PROBLEM_JSON_VALUE))
			.andExpect(jsonPath("$.code").value("validation.failed"))
			.andExpect(jsonPath("$.fields.fullName").exists())
			.andExpect(jsonPath("$.fields.email").exists())
			.andExpect(jsonPath("$.fields.phone").exists())
			.andExpect(jsonPath("$.fields.password").exists());
	}

	@Test
	void businessErrorsCarryACode() throws Exception {
		when(users.existsByEmailIgnoreCase("ana@example.ao")).thenReturn(true);

		mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(REGISTER_JSON))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("auth.email.taken"));
	}

	@Test
	void loginWithUnknownUserIs401() throws Exception {
		when(users.findByEmailIgnoreCase("nobody@example.ao")).thenReturn(Optional.empty());

		mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
			.content("{\"identifier\":\"nobody@example.ao\",\"password\":\"qualquer\"}"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("auth.credentials.invalid"));
	}

	@Test
	void meNeedsAToken() throws Exception {
		mvc.perform(get("/api/v1/me")).andExpect(status().isUnauthorized());
		mvc.perform(post("/api/v1/me/phone/send-code")).andExpect(status().isUnauthorized());
	}

	@Test
	void meReturnsTheSignedInUser() throws Exception {
		User ana = new User("Ana", "ana@example.ao", "+244923456789", "hash", Set.of(Role.GUEST));
		when(users.findById(ana.getId())).thenReturn(Optional.of(ana));

		mvc.perform(get("/api/v1/me").with(jwt().jwt(j -> j.subject(ana.getId().toString()))))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.email").value("ana@example.ao"))
			.andExpect(jsonPath("$.passwordHash").doesNotExist());
	}

	@Test
	void adminAreaIsClosedToOtherRoles() throws Exception {
		mvc.perform(get("/api/v1/admin/anything").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_HOST"))))
			.andExpect(status().isForbidden());
		// An admin gets past security (404 only because no admin endpoint exists yet).
		mvc.perform(get("/api/v1/admin/anything").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
			.andExpect(status().isNotFound());
	}

	@Test
	void ownerAreaIsClosedToGuests() throws Exception {
		UUID me = UUID.randomUUID();
		when(subscriptionService.get(me)).thenReturn(new SubscriptionResponse(Status.TRIAL, LocalDate.of(2027, 3, 10), 90L,
				new Usage(1, 4, 340_000)));
		mvc.perform(get("/api/v1/host/subscription")
			.with(jwt().jwt(j -> j.subject(me.toString())).authorities(new SimpleGrantedAuthority("ROLE_GUEST"))))
			.andExpect(status().isForbidden());
		mvc.perform(get("/api/v1/host/subscription")
			.with(jwt().jwt(j -> j.subject(me.toString())).authorities(new SimpleGrantedAuthority("ROLE_HOST"))))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("TRIAL"))
			.andExpect(jsonPath("$.trialEndsOn").value("2027-03-10"))
			.andExpect(jsonPath("$.usage.confirmedTotal").value(340_000));
	}

	@Test
	void accountChangesNeedAToken() throws Exception {
		mvc.perform(put("/api/v1/me/profile").contentType(MediaType.APPLICATION_JSON)
			.content("{\"fullName\":\"Ana\",\"locale\":\"en\"}"))
			.andExpect(status().isUnauthorized());
		mvc.perform(put("/api/v1/me/password").contentType(MediaType.APPLICATION_JSON)
			.content("{\"currentPassword\":\"a\",\"newPassword\":\"segredo-novo\"}"))
			.andExpect(status().isUnauthorized());
	}

	@Test
	void profileUpdateReturnsTheUserAndRefusesUnknownLanguages() throws Exception {
		User ana = new User("Ana", "ana@example.ao", "+244923456789", "hash", Set.of(Role.GUEST));
		when(users.findById(ana.getId())).thenReturn(Optional.of(ana));

		mvc.perform(put("/api/v1/me/profile").with(jwt().jwt(j -> j.subject(ana.getId().toString())))
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"fullName\":\"Ana Silva\",\"locale\":\"en\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.fullName").value("Ana Silva"))
			.andExpect(jsonPath("$.locale").value("en"));

		mvc.perform(put("/api/v1/me/profile").with(jwt().jwt(j -> j.subject(ana.getId().toString())))
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"fullName\":\"Ana Silva\",\"locale\":\"fr\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.fields.locale").exists());
	}

	@Test
	void passwordChangeChecksTheCurrentPassword() throws Exception {
		String hash = PasswordEncoderFactories.createDelegatingPasswordEncoder().encode("segredo-forte");
		User ana = new User("Ana", "ana@example.ao", "+244923456789", hash, Set.of(Role.GUEST));
		when(users.findById(ana.getId())).thenReturn(Optional.of(ana));

		mvc.perform(put("/api/v1/me/password").with(jwt().jwt(j -> j.subject(ana.getId().toString())))
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"currentPassword\":\"errado-errado\",\"newPassword\":\"segredo-novo\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("account.password.wrong"));

		mvc.perform(put("/api/v1/me/password").with(jwt().jwt(j -> j.subject(ana.getId().toString())))
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"currentPassword\":\"segredo-forte\",\"newPassword\":\"curta\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.fields.newPassword").exists());

		mvc.perform(put("/api/v1/me/password").with(jwt().jwt(j -> j.subject(ana.getId().toString())))
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"currentPassword\":\"segredo-forte\",\"newPassword\":\"segredo-novo\"}"))
			.andExpect(status().isNoContent());
	}

	@Test
	void frontendOriginIsAllowedByCors() throws Exception {
		mvc.perform(options("/api/v1/auth/login").header("Origin", "http://localhost:5173")
			.header("Access-Control-Request-Method", "POST"))
			.andExpect(status().isOk())
			.andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
		mvc.perform(options("/api/v1/auth/login").header("Origin", "https://evil.example")
			.header("Access-Control-Request-Method", "POST"))
			.andExpect(status().isForbidden());
	}

}
