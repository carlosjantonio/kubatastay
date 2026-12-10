package ao.kubatastay.availability;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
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

import ao.kubatastay.common.config.SecurityConfig;

/** Calendar endpoints, JSON and who may call what, with the service mocked. No database. */
@WebMvcTest(controllers = { HostCalendarController.class, PublicCalendarController.class },
		properties = { "kubatastay.jwt.secret=test-secret-0123456789abcdef-0123456789",
				"kubatastay.frontend-url=http://localhost:5173" })
@Import(SecurityConfig.class)
class CalendarWebLayerTests {

	final UUID userId = UUID.randomUUID();

	final UUID id = UUID.randomUUID();

	@Autowired
	MockMvc mvc;

	@MockitoBean
	CalendarService service;

	private RequestPostProcessor as(String role) {
		return jwt().jwt(j -> j.subject(userId.toString())).authorities(new SimpleGrantedAuthority("ROLE_" + role));
	}

	@Test
	void onlyOwnersCanChangePricesAndDates() throws Exception {
		String pricing = "{\"basePrice\":40000}";
		mvc.perform(put("/api/v1/host/properties/{id}/pricing", id).contentType(MediaType.APPLICATION_JSON)
			.content(pricing)).andExpect(status().isUnauthorized());
		mvc.perform(put("/api/v1/host/properties/{id}/pricing", id).with(as("GUEST"))
			.contentType(MediaType.APPLICATION_JSON).content(pricing)).andExpect(status().isForbidden());
		verifyNoInteractions(service);
		mvc.perform(put("/api/v1/host/properties/{id}/pricing", id).with(as("HOST"))
			.contentType(MediaType.APPLICATION_JSON).content(pricing)).andExpect(status().isOk());
		verify(service).savePricing(userId, id, new PricingRequest(null, 40_000L, null, null, null));
	}

	@Test
	void badPricesAreRejected() throws Exception {
		mvc.perform(put("/api/v1/host/properties/{id}/pricing", id).with(as("HOST"))
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"basePrice\":0,\"weekendPrice\":-1,\"minStay\":31,\"cleaningFee\":-5}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("validation.failed"))
			.andExpect(jsonPath("$.fields.length()").value(4));
	}

	@Test
	void aChangeNeedsTheValueForItsAction() throws Exception {
		String change = "{\"from\":\"2027-01-07\",\"to\":\"2027-01-09\",\"action\":\"%s\"%s}";
		for (String bad : List.of(change.formatted("SET_PRICE", ""), change.formatted("SET_AVAILABILITY", ",\"price\":5"))) {
			mvc.perform(put("/api/v1/host/properties/{id}/calendar", id).with(as("HOST"))
				.contentType(MediaType.APPLICATION_JSON).content(bad)).andExpect(status().isBadRequest());
		}
		verifyNoInteractions(service);
		mvc.perform(put("/api/v1/host/properties/{id}/calendar", id).with(as("PROPERTY_MANAGER"))
			.contentType(MediaType.APPLICATION_JSON).content(change.formatted("SET_AVAILABILITY", ",\"availableUnits\":0")))
			.andExpect(status().isNoContent());
		verify(service).change(eq(userId), eq(id), any());
	}

	@Test
	void guestsGetAQuoteWithoutLogin() throws Exception {
		LocalDate in = LocalDate.of(2027, 1, 7);
		when(service.quote(eq(id), any(), any(), any(), anyInt(), anyInt())).thenReturn(new QuoteResponse(null, in,
				in.plusDays(1), 1, 1, true, null, 1, List.of(new QuoteResponse.NightPrice(in, 40_000L)), 40_000L, 5_000,
				45_000L, "AOA"));
		mvc.perform(get("/api/v1/public/properties/{id}/quote", id).param("checkIn", "2027-01-07")
			.param("checkOut", "2027-01-08"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.total").value(45_000))
			.andExpect(jsonPath("$.nights[0].date").value("2027-01-07"));
		mvc.perform(get("/api/v1/public/properties/{id}/quote", id).param("checkIn", "2027-01-07")
			.param("checkOut", "2027-01-08").param("rooms", "0")).andExpect(status().isBadRequest());
		mvc.perform(get("/api/v1/public/properties/{id}/quote", id).param("checkIn", "amanhã")
			.param("checkOut", "2027-01-08")).andExpect(status().isBadRequest());
	}

}
