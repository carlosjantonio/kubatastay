package ao.kubatastay.property;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import ao.kubatastay.common.config.SecurityConfig;
import ao.kubatastay.common.web.ApiException;
import ao.kubatastay.property.PropertyResponse.PhotoResponse;

/** Controllers, JSON and who may call what, with the service mocked. No database. */
@WebMvcTest(controllers = { HostPropertyController.class, AdminPropertyController.class,
		PublicPropertyController.class },
		properties = { "kubatastay.jwt.secret=test-secret-0123456789abcdef-0123456789",
				"kubatastay.frontend-url=http://localhost:5173" })
@Import(SecurityConfig.class)
class PropertyWebLayerTests {

	private static final String HOTEL_JSON = """
			{"type":"HOTEL","title":"Hotel Baía Azul","province":"Luanda","city":"Luanda",
			 "cancellationPolicy":"FLEXIBLE","amenities":["WIFI","GENERATOR"]}
			""";

	final UUID userId = UUID.randomUUID();

	@Autowired
	MockMvc mvc;

	@MockitoBean
	PropertyService service;

	private RequestPostProcessor as(String role) {
		return jwt().jwt(j -> j.subject(userId.toString())).authorities(new SimpleGrantedAuthority("ROLE_" + role));
	}

	@Test
	void hostsAndManagersCanCreateListings() throws Exception {
		when(service.create(eq(userId), any())).thenReturn(PropertyResponse.from(new Property(userId, Fixtures.hotel())));

		mvc.perform(post("/api/v1/host/properties").with(as("HOST")).contentType(MediaType.APPLICATION_JSON)
			.content(HOTEL_JSON)).andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("DRAFT"));
		mvc.perform(post("/api/v1/host/properties").with(as("PROPERTY_MANAGER")).contentType(MediaType.APPLICATION_JSON)
			.content(HOTEL_JSON)).andExpect(status().isCreated());
	}

	@Test
	void guestsCannotUseOwnerEndpoints() throws Exception {
		mvc.perform(post("/api/v1/host/properties").with(as("GUEST")).contentType(MediaType.APPLICATION_JSON)
			.content(HOTEL_JSON)).andExpect(status().isForbidden());
		mvc.perform(get("/api/v1/host/properties")).andExpect(status().isUnauthorized());
	}

	@Test
	void hostsCannotReviewListings() throws Exception {
		UUID id = UUID.randomUUID();
		mvc.perform(post("/api/v1/admin/properties/{id}/approve", id).with(as("HOST")))
			.andExpect(status().isForbidden());
		mvc.perform(get("/api/v1/admin/properties").with(as("ADMIN"))).andExpect(status().isOk());
	}

	@Test
	void rejectNeedsAReason() throws Exception {
		mvc.perform(post("/api/v1/admin/properties/{id}/reject", UUID.randomUUID()).with(as("ADMIN"))
			.contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.fields.reason").exists());
	}

	@Test
	void missingFieldsAndUnknownValuesAreRejected() throws Exception {
		mvc.perform(post("/api/v1/host/properties").with(as("HOST")).contentType(MediaType.APPLICATION_JSON)
			.content("{\"type\":\"HOTEL\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.fields.title").exists())
			.andExpect(jsonPath("$.fields.city").exists());
		mvc.perform(post("/api/v1/host/properties").with(as("HOST")).contentType(MediaType.APPLICATION_JSON)
			.content(HOTEL_JSON.replace("HOTEL\"", "CASTLE\"")))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("request.unreadable"));
	}

	@Test
	void incompleteSubmitListsWhatIsMissing() throws Exception {
		UUID id = UUID.randomUUID();
		when(service.submitForReview(userId, id)).thenThrow(
				new ApiException(HttpStatus.BAD_REQUEST, "property.incomplete", "missing").with("missing",
						java.util.List.of("photos")));

		mvc.perform(post("/api/v1/host/properties/{id}/submit", id).with(as("HOST")))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("property.incomplete"))
			.andExpect(jsonPath("$.missing[0]").value("photos"));
	}

	@Test
	void photoUploadIsMultipart() throws Exception {
		UUID id = UUID.randomUUID();
		UUID photoId = UUID.randomUUID();
		when(service.addPhoto(eq(userId), eq(id), any()))
			.thenReturn(new PhotoResponse(photoId, "/api/v1/public/photos/" + photoId, 0));

		mvc.perform(multipart("/api/v1/host/properties/{id}/photos", id)
			.file(new MockMultipartFile("file", "a.jpg", "image/jpeg", Fixtures.JPEG))
			.with(as("HOST")))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.url").value("/api/v1/public/photos/" + photoId));
		verify(service).addPhoto(eq(userId), eq(id), any());
	}

	@Test
	void publicListingAndPhotosNeedNoLogin() throws Exception {
		UUID id = UUID.randomUUID();
		when(service.getPublic(id)).thenReturn(PublicPropertyResponse.from(Fixtures.readyHotel(UUID.randomUUID())));
		when(service.openPhoto(any())).thenReturn(
				new PropertyService.StoredPhoto("image/jpeg", new java.io.ByteArrayInputStream(Fixtures.JPEG)));

		mvc.perform(get("/api/v1/public/properties/{id}", id))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.title").value("Hotel Baía Azul"))
			.andExpect(jsonPath("$.address").doesNotExist());
		mvc.perform(get("/api/v1/public/photos/{id}", UUID.randomUUID()))
			.andExpect(status().isOk())
			.andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
				.string("Content-Type", "image/jpeg"));
	}

}
