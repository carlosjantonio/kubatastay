package ao.kubatastay.messaging;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import ao.kubatastay.messaging.ConversationResponse.BookingSummary;
import ao.kubatastay.messaging.ConversationResponse.Message;
import ao.kubatastay.messaging.ConversationResponse.Side;

@Repository
class ConversationRepository {

	private final JdbcClient jdbc;

	ConversationRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	record Row(UUID id, UUID propertyId, String propertyTitle, UUID photoId, Side mySide, String otherName,
			String lastMessage, Instant lastMessageAt, int unread) {
	}

	/** Who a message email goes to, and about what. */
	record Alert(UUID conversationId, UUID recipientId, String senderName, String propertyTitle, String text) {
	}

	private static final String SELECT = """
			SELECT c.id, c.property_id, p.title AS property_title,
			       (SELECT ph.id FROM property_photos ph WHERE ph.property_id = p.id
			        ORDER BY ph.position LIMIT 1) AS photo_id,
			       CASE WHEN c.guest_id = :me THEN 'GUEST' ELSE 'HOST' END AS my_side,
			       other.full_name AS other_name, last.body AS last_message, last.created_at AS last_message_at,
			       (SELECT count(*) FROM messages m
			        WHERE m.conversation_id = c.id AND m.sender_id <> :me
			          AND m.id > CASE WHEN c.guest_id = :me THEN c.guest_read_id ELSE c.host_read_id END) AS unread
			FROM conversations c
			JOIN properties p ON p.id = c.property_id
			JOIN users other ON other.id = CASE WHEN c.guest_id = :me THEN p.owner_id ELSE c.guest_id END
			LEFT JOIN messages last ON last.id = c.last_message_id
			WHERE (c.guest_id = :me OR p.owner_id = :me)
			""";

	/** The conversation's id, made now if this is the first time. */
	UUID open(UUID propertyId, UUID guestId) {
		jdbc.sql("""
				INSERT INTO conversations (id, property_id, guest_id) VALUES (:id, :propertyId, :guestId)
				ON CONFLICT (property_id, guest_id) DO NOTHING
				""")
			.param("id", UUID.randomUUID())
			.param("propertyId", propertyId)
			.param("guestId", guestId)
			.update();
		return jdbc.sql("SELECT id FROM conversations WHERE property_id = :propertyId AND guest_id = :guestId")
			.param("propertyId", propertyId)
			.param("guestId", guestId)
			.query(UUID.class)
			.single();
	}

	/** Only those with messages, the latest first. */
	List<Row> findMine(UUID me) {
		return jdbc.sql(SELECT + "AND c.last_message_id IS NOT NULL ORDER BY c.last_message_id DESC LIMIT 200")
			.param("me", me)
			.query(Row.class)
			.list();
	}

	/** Empty when it does not exist or is someone else's. */
	Optional<Row> findMine(UUID me, UUID id) {
		return jdbc.sql(SELECT + "AND c.id = :id").param("me", me).param("id", id).query(Row.class).optional();
	}

	/** How many conversations have something new for me. */
	int countUnread(UUID me) {
		return jdbc.sql("""
				SELECT count(*) FROM conversations c JOIN properties p ON p.id = c.property_id
				WHERE (c.guest_id = :me OR p.owner_id = :me)
				  AND EXISTS (SELECT 1 FROM messages m WHERE m.conversation_id = c.id AND m.sender_id <> :me
				              AND m.id > CASE WHEN c.guest_id = :me THEN c.guest_read_id ELSE c.host_read_id END)
				""").param("me", me).query(Integer.class).single();
	}

	List<BookingSummary> findBookings(UUID conversationId) {
		return jdbc.sql("""
				SELECT b.id, b.status, b.check_in, b.check_out
				FROM bookings b JOIN conversations c ON c.property_id = b.property_id AND c.guest_id = b.guest_id
				WHERE c.id = :id ORDER BY b.created_at DESC LIMIT 5
				""").param("id", conversationId).query(BookingSummary.class).list();
	}

	/** Oldest first. Newer than "after" when given, else the latest ones, or those just before "before". */
	List<Message> findMessages(UUID conversationId, UUID me, Long after, Long before, int limit) {
		String page = after != null ? "AND id > :after ORDER BY id" : "AND id < :before ORDER BY id DESC";
		return jdbc.sql("""
				SELECT * FROM (
				    SELECT id, sender_id = :me AS mine, body AS text, created_at AS sent_at
				    FROM messages WHERE conversation_id = :id %s LIMIT :limit) page
				ORDER BY id
				""".formatted(page))
			.param("id", conversationId)
			.param("me", me)
			.param("after", after)
			.param("before", before == null ? Long.MAX_VALUE : before)
			.param("limit", limit)
			.query(Message.class)
			.list();
	}

	/**
	 * Saves a message; its sender has then seen everything up to it. The
	 * conversation is locked first, so messages appear in the order of their ids
	 * and nobody asking for "newer than" can miss one.
	 */
	Message add(UUID conversationId, UUID sender, Side side, String text) {
		jdbc.sql("SELECT id FROM conversations WHERE id = :id FOR UPDATE")
			.param("id", conversationId)
			.query(UUID.class)
			.single();
		Message message = jdbc.sql("""
				INSERT INTO messages (conversation_id, sender_id, body, created_at)
				VALUES (:id, :sender, :text, clock_timestamp())
				RETURNING id, true AS mine, body AS text, created_at AS sent_at
				""")
			.param("id", conversationId)
			.param("sender", sender)
			.param("text", text)
			.query(Message.class)
			.single();
		jdbc.sql("UPDATE conversations SET last_message_id = :last, %s = :last WHERE id = :id".formatted(readColumn(side)))
			.param("last", message.id())
			.param("id", conversationId)
			.update();
		return message;
	}

	/** Never goes back, and never past what has been written. */
	void markRead(UUID conversationId, Side side, long upTo) {
		jdbc.sql("""
				UPDATE conversations SET %1$s = greatest(%1$s, least(:upTo, coalesce(last_message_id, 0))) WHERE id = :id
				""".formatted(readColumn(side))).param("upTo", upTo).param("id", conversationId).update();
	}

	/**
	 * Picks the conversations where this side has had an unread message since
	 * "since", and marks them so that nobody gets a second email before reading.
	 */
	List<Alert> claimAlerts(Side side, Instant since) {
		String me = side == Side.GUEST ? "c.guest_id" : "p.owner_id";
		String column = side == Side.GUEST ? "guest" : "host";
		return jdbc.sql("""
				WITH claimed AS (
				    UPDATE conversations c SET %1$s_notified_id = c.last_message_id
				    FROM properties p
				    WHERE p.id = c.property_id AND c.%1$s_notified_id <= c.%1$s_read_id
				      AND EXISTS (SELECT 1 FROM messages m WHERE m.conversation_id = c.id AND m.id > c.%1$s_read_id
				                  AND m.sender_id <> %2$s AND m.created_at <= :since)
				    RETURNING c.id, c.last_message_id, %2$s AS recipient_id, p.title)
				SELECT claimed.id AS conversation_id, recipient_id, u.full_name AS sender_name,
				       title AS property_title, m.body AS text
				FROM claimed JOIN messages m ON m.id = claimed.last_message_id JOIN users u ON u.id = m.sender_id
				""".formatted(column, me))
			.param("since", java.sql.Timestamp.from(since))
			.query(Alert.class)
			.list();
	}

	private static String readColumn(Side side) {
		return side == Side.GUEST ? "guest_read_id" : "host_read_id";
	}

}
