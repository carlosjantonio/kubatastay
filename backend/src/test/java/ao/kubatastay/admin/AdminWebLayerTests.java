package ao.kubatastay.admin;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan.Filter;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import ao.kubatastay.admin.AdminViews.Overview;
import ao.kubatastay.admin.AdminViews.Page;
import ao.kubatastay.booking.BookingStatus;
import ao.kubatastay.common.config.SecurityConfig;
import ao.kubatastay.dispute.DisputeService;
import ao.kubatastay.property.PropertyService;
import ao.kubatastay.review.ReviewService;
import ao.kubatastay.subscription.SubscriptionService;
import ao.kubatastay.verification.Verification.Document;
import ao.kubatastay.verification.Verification.IdType;
import ao.kubatastay.verification.VerificationService;
import ao.kubatastay.verification.VerificationService.OpenDocument;

/** The admin endpoints of every feature, with the services mocked. No database. */
@WebMvcTest(useDefaultFilters = false,
		includeFilters = @Filter(type = FilterType.REGEX,
				pattern = "ao\\.kubatastay\\.(admin|verification|dispute|review|property)\\..*Controller"),
		properties = { "kubatastay.jwt.secret=test-secret-0123456789abcdef-0123456789",
				"kubatastay.frontend-url=http://localhost:5173" })
@Import(SecurityConfig.class)
class AdminWebLayerTests {

	@Autowired
	MockMvc mvc;

	@MockitoBean
	AdminRepository admin;

	@MockitoBean
	SubscriptionService subscriptions;

	@MockitoBean
	VerificationService verifications;

	@MockitoBean
	DisputeService disputes;

	@MockitoBean
	ReviewService reviews;

	@MockitoBean
	PropertyService properties;

	final UUID me = UUID.randomUUID();

	final UUID id = UUID.randomUUID();

	private RequestPostProcessor as(String role) {
		return jwt().jwt(t -> t.subject(me.toString())).authorities(new SimpleGrantedAuthority("ROLE_" + role));
	}

	private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
		return request.contentType(MediaType.APPLICATION_JSON).content(body);
	}

	@Test
	void ownersAndGuestsGetNowhere() throws Exception {
		List<MockHttpServletRequestBuilder> all = List.of(get("/api/v1/admin/overview"), get("/api/v1/admin/owners"),
				get("/api/v1/admin/bookings"), get("/api/v1/admin/verifications"), get("/api/v1/admin/disputes"),
				get("/api/v1/admin/verifications/{id}/documents/ID", id),
				post("/api/v1/admin/verifications/{id}/approve", id), post("/api/v1/admin/reviews/{id}/hide", id),
				post("/api/v1/admin/properties/{id}/resume", id),
				json(post("/api/v1/admin/properties/{id}/pause", id), "{\"reason\":\"x\"}"),
				json(post("/api/v1/admin/disputes/{id}/resolve", id), "{\"resolution\":\"x\"}"),
				json(put("/api/v1/admin/owners/{id}/trial", id), "{\"endsOn\":\"2027-06-01\"}"));
		for (String role : new String[] { "GUEST", "HOST", "PROPERTY_MANAGER" }) {
			for (MockHttpServletRequestBuilder request : all) {
				mvc.perform(request.with(as(role))).andExpect(status().isForbidden());
			}
		}
		verifyNoInteractions(admin, subscriptions, verifications, disputes, reviews, properties);
	}

	@Test
	void adminsSeeCountsBookingsAndChangeTrials() throws Exception {
		when(admin.overview()).thenReturn(new Overview(2, 1, 3));
		mvc.perform(get("/api/v1/admin/overview").with(as("ADMIN")))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.openDisputes").value(3));
		when(admin.bookings("rui", BookingStatus.CONFIRMED, 0)).thenReturn(new Page<>(0, 0, 20, List.of()));
		mvc.perform(get("/api/v1/admin/bookings").param("q", " rui ").param("status", "CONFIRMED").with(as("ADMIN")))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.total").value(0));
		mvc.perform(json(put("/api/v1/admin/owners/{id}/trial", id), "{\"endsOn\":\"2027-06-01\"}").with(as("ADMIN")))
			.andExpect(status().isNoContent());
		verify(subscriptions).changeTrialEnd(me, id, LocalDate.of(2027, 6, 1));
	}

	@Test
	void documentsAreNeverCached() throws Exception {
		when(verifications.open(me, id, Document.ID))
			.thenReturn(new OpenDocument("image/jpeg", new ByteArrayInputStream(new byte[] { 1, 2 })));
		mvc.perform(get("/api/v1/admin/verifications/{id}/documents/ID", id).with(as("ADMIN")))
			.andExpect(status().isOk())
			.andExpect(content().contentType("image/jpeg"))
			.andExpect(header().string("Cache-Control", "no-store"))
			.andExpect(header().string("X-Content-Type-Options", "nosniff"));
	}

	@Test
	void ownersSendTwoFiles() throws Exception {
		var front = new MockMultipartFile("id", "bi.jpg", "image/jpeg", new byte[] { 1 });
		var proof = new MockMultipartFile("proof", "c.pdf", "application/pdf", new byte[] { 2 });
		mvc.perform(multipart("/api/v1/host/verification").file(front).file(proof).param("idType", "BI").with(as("HOST")))
			.andExpect(status().isCreated());
		verify(verifications).submit(me, IdType.BI, front, proof);
		mvc.perform(multipart("/api/v1/host/verification").file(front).param("idType", "BI").with(as("HOST")))
			.andExpect(status().isBadRequest());
		mvc.perform(multipart("/api/v1/host/verification").file(front).file(proof).param("idType", "BI").with(as("GUEST")))
			.andExpect(status().isForbidden());
	}

	@Test
	void reasonsAndOutcomesAreRequired() throws Exception {
		for (MockHttpServletRequestBuilder request : List.of(
				json(post("/api/v1/admin/verifications/{id}/reject", id), "{\"reason\":\" \"}"),
				json(post("/api/v1/admin/properties/{id}/pause", id), "{\"reason\":\"\"}"),
				json(post("/api/v1/admin/disputes/{id}/resolve", id), "{}"),
				json(post("/api/v1/bookings/{id}/dispute", id), "{\"category\":\"OTHER\",\"description\":\"\"}"))) {
			mvc.perform(request.with(as("ADMIN"))).andExpect(status().isBadRequest());
		}
		verifyNoInteractions(verifications, properties, disputes);
	}

}
