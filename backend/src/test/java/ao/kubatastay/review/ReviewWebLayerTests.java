package ao.kubatastay.review;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import ao.kubatastay.booking.Booking.Party;
import ao.kubatastay.common.config.SecurityConfig;
import ao.kubatastay.review.Reviews.Page;
import ao.kubatastay.review.Reviews.Rating;

/** Review endpoints with the service mocked. No database. */
@WebMvcTest(controllers = ReviewController.class,
		properties = { "kubatastay.jwt.secret=test-secret-0123456789abcdef-0123456789",
				"kubatastay.frontend-url=http://localhost:5173" })
@Import(SecurityConfig.class)
class ReviewWebLayerTests {

	@Autowired
	MockMvc mvc;

	@MockitoBean
	ReviewService service;

	final UUID me = UUID.randomUUID();

	final UUID id = UUID.randomUUID();

	private RequestPostProcessor as(String role) {
		return jwt().jwt(t -> t.subject(me.toString())).authorities(new SimpleGrantedAuthority("ROLE_" + role));
	}

	@Test
	void anyoneReadsAListingsReviews() throws Exception {
		when(service.ofProperty(id, 1)).thenReturn(new Page(new Rating(new BigDecimal("4.5"), 12), 0, 1, 10, List.of()));
		mvc.perform(get("/api/v1/public/properties/{id}/reviews", id).param("page", "1"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.rating.average").value(4.5))
			.andExpect(jsonPath("$.rating.count").value(12));
		mvc.perform(get("/api/v1/public/properties/{id}/reviews", id).param("page", "-1"))
			.andExpect(status().isBadRequest());
	}

	@Test
	void writingNeedsALoginAndTheOwnersSideNeedsAnOwner() throws Exception {
		String body = "{\"rating\":5,\"text\":\"Muito bom\"}";
		mvc.perform(post("/api/v1/bookings/{id}/review", id).contentType(MediaType.APPLICATION_JSON).content(body))
			.andExpect(status().isUnauthorized());
		for (String path : new String[] { "/api/v1/host/bookings/{id}/review", "/api/v1/host/reviews/{id}/reply" }) {
			mvc.perform(post(path, id).with(as("GUEST")).contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().isForbidden());
		}
		mvc.perform(get("/api/v1/host/bookings/{id}/guest-reviews", id).with(as("GUEST")))
			.andExpect(status().isForbidden());
		verifyNoInteractions(service);

		mvc.perform(post("/api/v1/bookings/{id}/review", id).with(as("GUEST"))
			.contentType(MediaType.APPLICATION_JSON)
			.content(body)).andExpect(status().isCreated());
		verify(service).write(eq(Party.GUEST), eq(me), eq(id), any());
		mvc.perform(post("/api/v1/host/bookings/{id}/review", id).with(as("HOST"))
			.contentType(MediaType.APPLICATION_JSON)
			.content(body)).andExpect(status().isCreated());
		verify(service).write(eq(Party.HOST), eq(me), eq(id), any());
	}

	@Test
	void starsAndTextAreChecked() throws Exception {
		for (String body : new String[] { "{\"rating\":0,\"text\":\"a\"}", "{\"rating\":6,\"text\":\"a\"}",
				"{\"text\":\"a\"}", "{\"rating\":3,\"text\":\" \"}",
				"{\"rating\":3,\"text\":\"" + "x".repeat(2001) + "\"}" }) {
			mvc.perform(post("/api/v1/bookings/{id}/review", id).with(as("GUEST"))
				.contentType(MediaType.APPLICATION_JSON)
				.content(body)).andExpect(status().isBadRequest());
		}
		verifyNoInteractions(service);
	}

}
