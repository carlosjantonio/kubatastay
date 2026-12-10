package ao.kubatastay.messaging;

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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import ao.kubatastay.common.config.SecurityConfig;

/** Messaging endpoints with the service mocked. No database. */
@WebMvcTest(controllers = MessagingController.class,
		properties = { "kubatastay.jwt.secret=test-secret-0123456789abcdef-0123456789",
				"kubatastay.frontend-url=http://localhost:5173" })
@Import(SecurityConfig.class)
class MessagingWebLayerTests {

	@Autowired
	MockMvc mvc;

	@MockitoBean
	MessagingService service;

	final UUID me = UUID.randomUUID();

	final UUID id = UUID.randomUUID();

	private RequestPostProcessor signedIn() {
		return jwt().jwt(t -> t.subject(me.toString()));
	}

	@Test
	void needsALogin() throws Exception {
		mvc.perform(get("/api/v1/conversations")).andExpect(status().isUnauthorized());
		when(service.countUnread(me)).thenReturn(3);
		mvc.perform(get("/api/v1/conversations/unread").with(signedIn()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.count").value(3));
	}

	@Test
	void emptyLongAndAimlessRequestsAreRejected() throws Exception {
		for (String text : new String[] { " ", "x".repeat(2001) }) {
			mvc.perform(post("/api/v1/conversations/{id}/messages", id).with(signedIn())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"text\":\"" + text + "\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fields.text").exists());
		}
		for (String body : new String[] { "{}", "{\"propertyId\":\"" + id + "\",\"bookingId\":\"" + id + "\"}" }) {
			mvc.perform(post("/api/v1/conversations").with(signedIn()).contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().isBadRequest());
		}
		verifyNoInteractions(service);
	}

	@Test
	void sendsAndMarksRead() throws Exception {
		mvc.perform(post("/api/v1/conversations/{id}/messages", id).with(signedIn())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"text\":\"Olá\"}")).andExpect(status().isCreated());
		verify(service).send(me, id, "Olá");
		mvc.perform(post("/api/v1/conversations/{id}/read", id).param("upTo", "7").with(signedIn()))
			.andExpect(status().isNoContent());
		verify(service).markRead(me, id, 7);
	}

}
