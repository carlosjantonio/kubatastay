package ao.kubatastay.messaging;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import ao.kubatastay.messaging.ConversationResponse.Details;
import ao.kubatastay.messaging.ConversationResponse.Message;

/** The signed-in person's conversations, as guest and as owner. */
@RestController
@RequestMapping("/api/v1/conversations")
class MessagingController {

	private final MessagingService service;

	MessagingController(MessagingService service) {
		this.service = service;
	}

	private static UUID user(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}

	@PostMapping
	Details open(@AuthenticationPrincipal Jwt jwt, @Validated @RequestBody OpenConversationRequest request) {
		return service.open(user(jwt), request);
	}

	@GetMapping
	List<ConversationResponse> list(@AuthenticationPrincipal Jwt jwt) {
		return service.list(user(jwt));
	}

	@GetMapping("/unread")
	Map<String, Integer> unread(@AuthenticationPrincipal Jwt jwt) {
		return Map.of("count", service.countUnread(user(jwt)));
	}

	@GetMapping("/{id}")
	Details get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
		return service.get(user(jwt), id);
	}

	/** The latest messages; those newer than "after"; or the ones just before "before". Oldest first, 50 at most. */
	@GetMapping("/{id}/messages")
	List<Message> messages(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
			@RequestParam(required = false) Long after, @RequestParam(required = false) Long before) {
		return service.messages(user(jwt), id, after, before);
	}

	@PostMapping("/{id}/messages")
	@ResponseStatus(HttpStatus.CREATED)
	Message send(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Validated @RequestBody MessageRequest request) {
		return service.send(user(jwt), id, request.text());
	}

	@PostMapping("/{id}/read")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void read(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestParam long upTo) {
		service.markRead(user(jwt), id, upTo);
	}

}
