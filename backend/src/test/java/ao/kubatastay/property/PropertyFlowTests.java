package ao.kubatastay.property;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import ao.kubatastay.TestcontainersConfiguration;

/** Needs Docker: the whole listing flow against PostgreSQL 18, with the first admin created from settings. */
@Tag("db")
@SpringBootTest(properties = { "kubatastay.admin.email=admin@kubatastay.ao", "kubatastay.admin.phone=+244900000001",
		"kubatastay.admin.password=admin-password-123" })
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class PropertyFlowTests {

	private static final AtomicInteger counter = new AtomicInteger(500_000);

	private static final Pattern TOKEN = Pattern.compile("\"accessToken\":\"([^\"]+)\"");

	private static final Pattern ID = Pattern.compile("^\\{\"id\":\"([^\"]+)\"");

	@TempDir
	static Path photoDir;

	@DynamicPropertySource
	static void photos(DynamicPropertyRegistry registry) {
		registry.add("kubatastay.photos.dir", () -> photoDir.toString());
		registry.add("kubatastay.documents.dir", () -> photoDir.resolve("documents").toString());
	}

	@Autowired
	MockMvc mvc;

	@Test
	void hostListsAHotelAdminApprovesItGuestsSeeIt() throws Exception {
		String host = register("HOST");
		String guest = register("GUEST");
		String admin = login("admin@kubatastay.ao", "admin-password-123");

		// Draft
		String id = idOf(mvc.perform(post("/api/v1/host/properties").header("Authorization", host)
			.contentType(MediaType.APPLICATION_JSON).content("""
					{"type":"HOTEL","title":"Hotel Baía Azul","description":"Quartos com vista para a baía de Luanda, perto da Marginal.",
					 "province":"Luanda","city":"Luanda","neighbourhood":"Ingombota","address":"Rua Major Kanhangulo 10",
					 "latitude":-8.812345,"longitude":13.234567,"checkInFrom":"14:00","checkOutUntil":"11:00",
					 "cancellationPolicy":"FLEXIBLE","amenities":["WIFI","GENERATOR"],"whatsapp":"923 456 789"}
					"""))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.status").value("DRAFT"))
			.andReturn().getResponse().getContentAsString());

		// Not ready yet
		mvc.perform(post("/api/v1/host/properties/{id}/submit", id).header("Authorization", host))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.missing").isArray());

		// Not visible to the public, nor to other users
		mvc.perform(get("/api/v1/public/properties/{id}", id)).andExpect(status().isNotFound());
		mvc.perform(get("/api/v1/host/properties/{id}", id).header("Authorization", register("HOST")))
			.andExpect(status().isNotFound());

		// Room type and photos
		mvc.perform(post("/api/v1/host/properties/{id}/room-types", id).header("Authorization", host)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"name\":\"Duplo\",\"capacity\":2,\"beds\":\"1 cama de casal\",\"unitCount\":4}"))
			.andExpect(status().isCreated());
		String firstPhotoUrl = null;
		for (int i = 0; i < Property.MIN_PHOTOS; i++) {
			String body = mvc.perform(multipart("/api/v1/host/properties/{id}/photos", id)
				.file(new MockMultipartFile("file", "p.jpg", "image/jpeg", Fixtures.JPEG))
				.header("Authorization", host))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
			if (firstPhotoUrl == null) {
				Matcher m = Pattern.compile("\"url\":\"([^\"]+)\"").matcher(body);
				assertThat(m.find()).isTrue();
				firstPhotoUrl = m.group(1);
			}
		}
		mvc.perform(multipart("/api/v1/host/properties/{id}/photos", id)
			.file(new MockMultipartFile("file", "p.jpg", "image/jpeg", "not an image".getBytes()))
			.header("Authorization", host))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("property.photo.type"));

		// Submit and review
		mvc.perform(post("/api/v1/host/properties/{id}/submit", id).header("Authorization", host))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("PENDING_REVIEW"));
		mvc.perform(get("/api/v1/admin/properties").header("Authorization", guest)).andExpect(status().isForbidden());
		mvc.perform(get("/api/v1/admin/properties").header("Authorization", admin))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[?(@.property.id == '%s')]".formatted(id)).exists());
		mvc.perform(post("/api/v1/admin/properties/{id}/approve", id).header("Authorization", admin))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("property.owner.unverified"));
		mvc.perform(multipart("/api/v1/host/verification")
			.file(new MockMultipartFile("id", "bi.jpg", "image/jpeg", Fixtures.JPEG))
			.file(new MockMultipartFile("proof", "contrato.pdf", "application/pdf", "%PDF-1.7".getBytes()))
			.param("idType", "BI")
			.header("Authorization", host)).andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("PENDING"));
		String ownerId = com.jayway.jsonpath.JsonPath.read(mvc.perform(get("/api/v1/me").header("Authorization", host))
			.andReturn().getResponse().getContentAsString(), "$.id");
		mvc.perform(post("/api/v1/admin/verifications/{id}/approve", ownerId).header("Authorization", admin))
			.andExpect(status().isNoContent());
		mvc.perform(post("/api/v1/admin/properties/{id}/approve", id).header("Authorization", admin))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("APPROVED"));

		// Live
		mvc.perform(get("/api/v1/public/properties/{id}", id))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.roomTypes[0].unitCount").value(4))
			.andExpect(jsonPath("$.photos.length()").value(Property.MIN_PHOTOS))
			.andExpect(jsonPath("$.amenities.length()").value(2))
			.andExpect(jsonPath("$.whatsapp").value("+244923456789"))
			.andExpect(jsonPath("$.approxLatitude").value(-8.81))
			.andExpect(jsonPath("$.address").doesNotExist());
		mvc.perform(get(firstPhotoUrl))
			.andExpect(status().isOk())
			.andExpect(content().contentType("image/jpeg"))
			.andExpect(content().bytes(Fixtures.JPEG));

		// Guests cannot list places
		mvc.perform(post("/api/v1/host/properties").header("Authorization", guest)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"type\":\"HOME\",\"title\":\"Casa\",\"province\":\"Luanda\",\"city\":\"Luanda\"}"))
			.andExpect(status().isForbidden());
	}

	@Test
	void rejectedListingShowsTheReasonAndCanBeDeleted() throws Exception {
		String host = register("PROPERTY_MANAGER");
		String admin = login("admin@kubatastay.ao", "admin-password-123");
		String id = idOf(mvc.perform(post("/api/v1/host/properties").header("Authorization", host)
			.contentType(MediaType.APPLICATION_JSON).content("""
					{"type":"HOME","title":"Casa na Ilha","description":"Casa inteira com três quartos, a 5 minutos da praia.",
					 "province":"Luanda","city":"Luanda","address":"Ilha do Cabo","maxGuests":6,"bedrooms":3,"bathrooms":2}
					"""))
			.andExpect(status().isCreated())
			.andReturn().getResponse().getContentAsString());
		for (int i = 0; i < Property.MIN_PHOTOS; i++) {
			mvc.perform(multipart("/api/v1/host/properties/{id}/photos", id)
				.file(new MockMultipartFile("file", "p.png", "image/png", Fixtures.PNG))
				.header("Authorization", host)).andExpect(status().isCreated());
		}
		mvc.perform(post("/api/v1/host/properties/{id}/submit", id).header("Authorization", host))
			.andExpect(status().isOk());
		mvc.perform(post("/api/v1/admin/properties/{id}/reject", id).header("Authorization", admin)
			.contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"As fotos estão escuras\"}"))
			.andExpect(status().isOk());

		mvc.perform(get("/api/v1/host/properties/{id}", id).header("Authorization", host))
			.andExpect(jsonPath("$.status").value("REJECTED"))
			.andExpect(jsonPath("$.rejectionReason").value("As fotos estão escuras"));
		mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
			.delete("/api/v1/host/properties/{id}", id).header("Authorization", host))
			.andExpect(status().isNoContent());
		mvc.perform(get("/api/v1/host/properties/{id}", id).header("Authorization", host))
			.andExpect(status().isNotFound());
	}

	private String register(String accountType) throws Exception {
		int n = counter.incrementAndGet();
		String body = mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"fullName":"Ana","email":"owner%d@example.ao","phone":"923%d","password":"segredo-forte","accountType":"%s"}
					""".formatted(n, n, accountType)))
			.andExpect(status().isCreated())
			.andReturn().getResponse().getContentAsString();
		return bearer(body);
	}

	private String login(String identifier, String password) throws Exception {
		String body = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
			.content("{\"identifier\":\"%s\",\"password\":\"%s\"}".formatted(identifier, password)))
			.andExpect(status().isOk())
			.andReturn().getResponse().getContentAsString();
		return bearer(body);
	}

	private static String bearer(String body) {
		Matcher m = TOKEN.matcher(body);
		assertThat(m.find()).isTrue();
		return "Bearer " + m.group(1);
	}

	private static String idOf(String body) {
		Matcher m = ID.matcher(body);
		assertThat(m.find()).as(body).isTrue();
		return m.group(1);
	}

}
