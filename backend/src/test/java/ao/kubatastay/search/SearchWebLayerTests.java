package ao.kubatastay.search;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import ao.kubatastay.common.config.SecurityConfig;

/** Search parameters, with the service mocked. No database. */
@WebMvcTest(controllers = SearchController.class,
		properties = { "kubatastay.jwt.secret=test-secret-0123456789abcdef-0123456789",
				"kubatastay.frontend-url=http://localhost:5173" })
@Import(SecurityConfig.class)
class SearchWebLayerTests {

	@Autowired
	MockMvc mvc;

	@MockitoBean
	SearchService service;

	@Test
	void anyoneCanSearchAndEverythingIsOptional() throws Exception {
		when(service.search(any())).thenReturn(new SearchResponse("AOA", 0, 0, 20, List.of()));
		mvc.perform(get("/api/v1/public/search")).andExpect(status().isOk()).andExpect(jsonPath("$.total").value(0));
		verify(service).search(new SearchRequest(null, null, null, 1, null, null, null, 0, 20));

		mvc.perform(get("/api/v1/public/search").param("q", "Talatona").param("checkIn", "2027-01-07")
			.param("checkOut", "2027-01-09").param("guests", "2").param("type", "HOME").param("maxPrice", "50000"))
			.andExpect(status().isOk());
		verify(service).search(new SearchRequest("Talatona", LocalDate.of(2027, 1, 7), LocalDate.of(2027, 1, 9), 2,
				StayType.HOME, null, 50_000L, 0, 20));
	}

	@Test
	void badParametersAreRejected() throws Exception {
		for (String[] bad : new String[][] { { "guests", "0" }, { "size", "51" }, { "page", "-1" }, { "minPrice", "-1" },
				{ "checkIn", "amanhã" }, { "type", "CASTLE" }, { "q", "x".repeat(101) } }) {
			mvc.perform(get("/api/v1/public/search").param(bad[0], bad[1]))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fields." + bad[0]).exists());
		}
		verifyNoInteractions(service);
	}

}
