package ao.kubatastay.notification;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import ao.kubatastay.common.config.SecurityConfig;
import ao.kubatastay.common.web.ApiException;
import ao.kubatastay.notification.MailSettings.Security;

/** Admin > Email over HTTP, with the service mocked. No database, no SMTP. */
@WebMvcTest(controllers = MailSettingsController.class,
		properties = { "kubatastay.jwt.secret=test-secret-0123456789abcdef-0123456789",
				"kubatastay.frontend-url=http://localhost:5173" })
@Import(SecurityConfig.class)
class MailSettingsWebLayerTests {

	private static final String SETTINGS = """
			{"host":"smtp.example.ao","port":587,"security":"STARTTLS","username":"kubata","password":"pw",
			 "fromName":"Kubata Stay","fromAddress":"reservas@kubata.ao"}""";

	@Autowired
	MockMvc mvc;

	@MockitoBean
	MailSettingsService settings;

	final UUID me = UUID.randomUUID();

	private RequestPostProcessor as(String role) {
		return jwt().jwt(t -> t.subject(me.toString())).authorities(new SimpleGrantedAuthority("ROLE_" + role));
	}

	private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
		return request.contentType(MediaType.APPLICATION_JSON).content(body);
	}

	@Test
	void onlyAdmins() throws Exception {
		List<MockHttpServletRequestBuilder> all = List.of(get("/api/v1/admin/mail-settings"),
				json(put("/api/v1/admin/mail-settings"), SETTINGS),
				json(post("/api/v1/admin/mail-settings/test"), "{\"settings\":" + SETTINGS + ",\"to\":\"a@b.ao\"}"));
		for (String role : new String[] { "GUEST", "HOST", "PROPERTY_MANAGER" }) {
			for (MockHttpServletRequestBuilder request : all) {
				mvc.perform(request.with(as(role))).andExpect(status().isForbidden());
			}
		}
		verifyNoInteractions(settings);
	}

	@Test
	void thePasswordIsNeverSentBack() throws Exception {
		when(settings.view()).thenReturn(new MailSettingsView("smtp.example.ao", 587, Security.STARTTLS, "kubata", true,
				"Kubata Stay", "reservas@kubata.ao", null));
		mvc.perform(get("/api/v1/admin/mail-settings").with(as("ADMIN")))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.passwordSet").value(true))
			.andExpect(jsonPath("$.password").doesNotExist());
	}

	@Test
	void savesValidSettingsOnly() throws Exception {
		mvc.perform(json(put("/api/v1/admin/mail-settings"), SETTINGS).with(as("ADMIN"))).andExpect(status().isOk());
		verify(settings).save(eq(me), any());
		for (String bad : List.of(SETTINGS.replace("reservas@kubata.ao", "not an email"),
				SETTINGS.replace("587", "70000"), SETTINGS.replace("smtp.example.ao", "smtp.example.ao\\r\\nRCPT"),
				SETTINGS.replace("Kubata Stay", "Kubata\\r\\nBcc: x@y.ao"), SETTINGS.replace("STARTTLS", "TLS9"))) {
			mvc.perform(json(put("/api/v1/admin/mail-settings"), bad).with(as("ADMIN"))).andExpect(status().isBadRequest());
		}
	}

	@Test
	void aFailedTestSaysWhy() throws Exception {
		doThrow(new ApiException(HttpStatus.BAD_GATEWAY, "mail.sendFailed", "535 Authentication failed"))
			.when(settings)
			.sendTest(eq(me), any(), eq("me@kubata.ao"));
		mvc.perform(json(post("/api/v1/admin/mail-settings/test"), "{\"settings\":" + SETTINGS + ",\"to\":\"me@kubata.ao\"}")
			.with(as("ADMIN")))
			.andExpect(status().isBadGateway())
			.andExpect(jsonPath("$.code").value("mail.sendFailed"))
			.andExpect(jsonPath("$.detail").value("535 Authentication failed"));
	}

}
