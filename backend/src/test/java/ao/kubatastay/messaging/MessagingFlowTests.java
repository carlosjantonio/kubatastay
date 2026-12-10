package ao.kubatastay.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import ao.kubatastay.TestcontainersConfiguration;
import ao.kubatastay.messaging.ConversationRepository.Alert;
import ao.kubatastay.messaging.ConversationResponse.Message;
import ao.kubatastay.messaging.ConversationResponse.Side;
import ao.kubatastay.property.Fixtures;
import ao.kubatastay.property.Property;
import ao.kubatastay.property.PropertyRepository;
import ao.kubatastay.user.Role;
import ao.kubatastay.user.User;
import ao.kubatastay.user.UserRepository;

/** Needs Docker: conversations against PostgreSQL 18. The email job's delay is a day, so it stays out of the way. */
@Tag("db")
@SpringBootTest(properties = "kubatastay.messaging.email-delay=1d")
@Import(TestcontainersConfiguration.class)
class MessagingFlowTests {

	@Autowired
	MessagingService service;

	@Autowired
	ConversationRepository conversations;

	@Autowired
	PropertyRepository properties;

	@Autowired
	UserRepository users;

	UUID host;

	UUID guest;

	OpenConversationRequest aboutTheHotel;

	@BeforeEach
	void people() {
		host = user("Ana Silva", Role.HOST);
		guest = user("Rui Neto", Role.GUEST);
		Property p = Fixtures.readyHotel(host);
		p.submitForReview();
		p.approve(null);
		aboutTheHotel = new OpenConversationRequest(properties.save(p).getId(), null);
	}

	private UUID user(String name, Role role) {
		UUID unique = UUID.randomUUID();
		User user = new User(name, unique + "@example.ao",
				"+2449" + String.valueOf(Math.abs(unique.getMostSignificantBits())).substring(0, 8), "x", Set.of(role));
		user.markPhoneVerified();
		return users.save(user).getId();
	}

	@Test
	void aChatFromFirstMessageToRead() {
		UUID id = service.open(guest, aboutTheHotel).conversation().id();
		assertThat(service.open(guest, aboutTheHotel).conversation().id()).isEqualTo(id);
		assertThat(service.list(host)).isEmpty();

		service.send(guest, id, "Há estacionamento?");
		Message second = service.send(guest, id, "E gerador?");
		ConversationResponse seenByHost = service.list(host).getFirst();
		assertThat(seenByHost.unread()).isEqualTo(2);
		assertThat(seenByHost.otherName()).isEqualTo("Rui Neto");
		assertThat(seenByHost.lastMessage()).isEqualTo("E gerador?");
		assertThat(seenByHost.photoUrl()).startsWith("/api/v1/public/photos/");
		assertThat(service.countUnread(host)).isEqualTo(1);
		assertThat(service.countUnread(guest)).isZero();

		service.markRead(host, id, Long.MAX_VALUE);
		assertThat(service.countUnread(host)).isZero();
		Message answer = service.send(host, id, "Sim, os dois.");
		assertThat(service.list(guest).getFirst().unread()).isEqualTo(1);
		assertThat(service.messages(guest, id, second.id(), null)).extracting(Message::id).containsExactly(answer.id());
		assertThat(service.messages(guest, id, null, null)).extracting(Message::mine).containsExactly(true, true, false);
		assertThat(service.list(user("Eva Dias", Role.GUEST))).isEmpty();
	}

	@Test
	void longChatsComeInPages() {
		UUID id = service.open(guest, aboutTheHotel).conversation().id();
		for (int i = 0; i < 60; i++) {
			service.send(guest, id, "m" + i);
		}
		List<Message> latest = service.messages(host, id, null, null);
		assertThat(latest).hasSize(50);
		assertThat(latest.getLast().text()).isEqualTo("m59");
		assertThat(service.messages(host, id, null, latest.getFirst().id())).extracting(Message::text)
			.hasSize(10)
			.startsWith("m0")
			.endsWith("m9");
	}

	@Test
	void oneEmailUntilTheMessageIsRead() {
		UUID id = service.open(guest, aboutTheHotel).conversation().id();
		Instant before = Instant.now().minusSeconds(5);
		service.send(guest, id, "Primeira");
		assertThat(alerts(Side.HOST, id, before)).isEmpty();
		Instant later = Instant.now().plusSeconds(60);
		assertThat(alerts(Side.HOST, id, later)).singleElement().satisfies(a -> {
			assertThat(a.recipientId()).isEqualTo(host);
			assertThat(a.senderName()).isEqualTo("Rui Neto");
			assertThat(a.text()).isEqualTo("Primeira");
		});
		service.send(guest, id, "Segunda");
		assertThat(alerts(Side.HOST, id, later)).isEmpty();
		assertThat(alerts(Side.GUEST, id, later)).isEmpty();

		service.send(host, id, "Resposta");
		assertThat(alerts(Side.GUEST, id, later)).hasSize(1);
		service.send(guest, id, "Terceira");
		assertThat(alerts(Side.HOST, id, later)).hasSize(1);
	}

	private List<Alert> alerts(Side side, UUID id, Instant since) {
		return conversations.claimAlerts(side, since).stream().filter(a -> a.conversationId().equals(id)).toList();
	}

	@Test
	void openingAndWritingAtTheSameMomentKeepsOneConversationInOrder() throws Exception {
		List<Callable<UUID>> writers = IntStream.range(0, 12).<Callable<UUID>>mapToObj(i -> () -> {
			UUID id = service.open(guest, aboutTheHotel).conversation().id();
			service.send(i % 2 == 0 ? guest : host, id, "m" + i);
			return id;
		}).toList();
		UUID id = null;
		try (var pool = Executors.newFixedThreadPool(6)) {
			for (Future<UUID> result : pool.invokeAll(writers)) {
				assertThat(id == null || id.equals(result.get())).isTrue();
				id = result.get();
			}
		}
		List<Message> all = service.messages(guest, id, null, null);
		assertThat(all).hasSize(12).isSortedAccordingTo(java.util.Comparator.comparing(Message::sentAt));
		assertThat(service.list(guest).getFirst().lastMessage()).isEqualTo(all.getLast().text());
	}

}
