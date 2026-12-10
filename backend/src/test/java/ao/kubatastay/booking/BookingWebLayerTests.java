package ao.kubatastay.booking;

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

import ao.kubatastay.common.config.SecurityConfig;
import ao.kubatastay.common.web.ApiException;

/** Booking endpoints: who may call them and what they accept. The service is mocked. No database. */
@WebMvcTest(controllers = { GuestBookingController.class, HostBookingController.class },
		properties = { "kubatastay.jwt.secret=test-secret-0123456789abcdef-0123456789",
				"kubatastay.frontend-url=http://localhost:5173" })
@Import(SecurityConfig.class)
class BookingWebLayerTests {

	@Autowired
	MockMvc mvc;

	@MockitoBean
	BookingService service;

	final UUID me = UUID.randomUUID();

	private RequestPostProcessor as(String role) {
		return jwt().jwt(t -> t.subject(me.toString())).authorities(new SimpleGrantedAuthority("ROLE_" + role));
	}

	@Test
	void bookingsNeedALoginAndOwnersPagesAnOwner() throws Exception {
		mvc.perform(get("/api/v1/bookings")).andExpect(status().isUnauthorized());
		mvc.perform(get("/api/v1/bookings").with(as("GUEST"))).andExpect(status().isOk());
		mvc.perform(get("/api/v1/host/bookings").with(as("GUEST"))).andExpect(status().isForbidden());
		mvc.perform(post("/api/v1/host/bookings/{id}/confirm", me).with(as("GUEST"))).andExpect(status().isForbidden());
		mvc.perform(get("/api/v1/host/bookings").with(as("HOST"))).andExpect(status().isOk());
	}

	@Test
	void requestsAreValidated() throws Exception {
		mvc.perform(post("/api/v1/bookings").with(as("GUEST")).contentType(MediaType.APPLICATION_JSON)
			.content("{\"rooms\":0,\"guests\":1}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.fields.propertyId").exists())
			.andExpect(jsonPath("$.fields.checkIn").exists())
			.andExpect(jsonPath("$.fields.rooms").exists())
			.andExpect(jsonPath("$.fields.expectedTotal").exists());
		mvc.perform(post("/api/v1/host/properties/{id}/bookings", me).with(as("HOST"))
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"checkIn":"2027-01-07","checkOut":"2027-01-09","rooms":1,"guests":1,"source":"APP","guestName":"Zé"}
					"""))
			.andExpect(status().isBadRequest());
		verifyNoInteractions(service);
	}

	@Test
	void conflictsCarryTheirCodeAndDetails() throws Exception {
		when(service.request(eq(me), any()))
			.thenThrow(ApiException.conflict("booking.priceChanged", "The price changed").with("total", 90_000));
		mvc.perform(post("/api/v1/bookings").with(as("GUEST")).contentType(MediaType.APPLICATION_JSON)
			.content("{\"propertyId\":\"" + me
					+ "\",\"checkIn\":\"2027-01-07\",\"checkOut\":\"2027-01-09\",\"rooms\":1,\"guests\":1,\"expectedTotal\":1}"))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("booking.priceChanged"))
			.andExpect(jsonPath("$.total").value(90_000));
	}

	@Test
	void reasonsReachTheService() throws Exception {
		UUID id = UUID.randomUUID();
		mvc.perform(post("/api/v1/host/bookings/{id}/decline", id).with(as("HOST"))
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"reason\":\"Obras\"}")).andExpect(status().isOk());
		verify(service).decline(me, id, "Obras");
		mvc.perform(post("/api/v1/bookings/{id}/cancel", id).with(as("GUEST"))
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"reason\":\"" + "x".repeat(501) + "\"}")).andExpect(status().isBadRequest());
	}

}
