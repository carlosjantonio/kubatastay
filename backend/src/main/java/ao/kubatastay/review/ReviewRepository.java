package ao.kubatastay.review;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import ao.kubatastay.booking.Booking.Party;
import ao.kubatastay.review.Reviews.GuestRating;
import ao.kubatastay.review.Reviews.Rating;
import ao.kubatastay.review.Reviews.Review;

/** Anything shown to other people is read from the view visible_reviews, never from the table. */
@Repository
class ReviewRepository {

	private final JdbcClient jdbc;

	ReviewRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** A finished stay with one of its reviews, or with none when author is null. */
	record Row(UUID bookingId, Instant completedAt, Party author, boolean visible, boolean removed, UUID id, Integer rating, String text,
			Instant writtenAt, String authorName, String reply) {
	}

	private static final String FINISHED = """
			SELECT b.id AS booking_id, b.completed_at, r.author, v.id IS NOT NULL AS visible,
			       r.hidden_at IS NOT NULL AS removed, r.id, r.rating,
			       r.body AS text, r.created_at AS written_at, split_part(u.full_name, ' ', 1) AS author_name, r.reply
			FROM bookings b
			JOIN properties p ON p.id = b.property_id
			LEFT JOIN reviews r ON r.booking_id = b.id
			LEFT JOIN visible_reviews v ON v.id = r.id
			LEFT JOIN users u ON u.id = CASE WHEN r.author = 'GUEST' THEN b.guest_id ELSE p.owner_id END
			WHERE b.status = 'COMPLETED' AND b.guest_id IS NOT NULL AND %s
			ORDER BY b.completed_at DESC, b.id
			""";

	/** Finished stays of this guest or of this owner's listings. */
	List<Row> findFinished(Party side, UUID me) {
		return jdbc.sql(FINISHED.formatted(mine(side))).param("me", me).query(Row.class).list();
	}

	List<Row> findFinished(Party side, UUID me, UUID bookingId) {
		return jdbc.sql(FINISHED.formatted(mine(side) + " AND b.id = :bookingId"))
			.param("me", me)
			.param("bookingId", bookingId)
			.query(Row.class)
			.list();
	}

	private static String mine(Party side) {
		return side == Party.GUEST ? "b.guest_id = :me" : "p.owner_id = :me";
	}

	/** False when this side had already written. */
	boolean add(UUID bookingId, Party author, int rating, String text) {
		return jdbc.sql("""
				INSERT INTO reviews (id, booking_id, author, rating, body) VALUES (:id, :bookingId, :author, :rating, :text)
				ON CONFLICT (booking_id, author) DO NOTHING
				""")
			.param("id", UUID.randomUUID())
			.param("bookingId", bookingId)
			.param("author", author.name())
			.param("rating", rating)
			.param("text", text)
			.update() == 1;
	}

	/** False when there is no such review. Taking one down twice changes nothing. */
	boolean hide(UUID reviewId, UUID adminId) {
		return jdbc.sql("""
				UPDATE reviews SET hidden_at = coalesce(hidden_at, now()), hidden_by = coalesce(hidden_by, :adminId)
				WHERE id = :id
				""").param("adminId", adminId).param("id", reviewId).update() == 1;
	}

	/** Whether a published review of one of this owner's listings has a reply already; empty when there is no such review. */
	Optional<Boolean> hasReply(UUID ownerId, UUID reviewId) {
		return jdbc.sql("""
				SELECT v.reply IS NOT NULL FROM visible_reviews v JOIN properties p ON p.id = v.property_id
				WHERE v.id = :id AND v.author = 'GUEST' AND p.owner_id = :ownerId
				""").param("id", reviewId).param("ownerId", ownerId).query(Boolean.class).optional();
	}

	/** False when someone was faster. */
	boolean reply(UUID reviewId, String text) {
		return jdbc.sql("UPDATE reviews SET reply = :text, replied_at = now() WHERE id = :id AND reply IS NULL")
			.param("text", text)
			.param("id", reviewId)
			.update() == 1;
	}

	private static final String OF_PROPERTY = "v.author = 'GUEST' AND v.property_id = :about";

	private static final String OF_GUEST = "v.author = 'HOST' AND v.guest_id = :about";

	Rating ratingOfProperty(UUID propertyId) {
		return rating(OF_PROPERTY, propertyId);
	}

	Rating ratingOfGuest(UUID guestId) {
		return rating(OF_GUEST, guestId);
	}

	int countRemovedOfProperty(UUID propertyId) {
		return countRemoved(OF_PROPERTY, propertyId);
	}

	int countRemovedOfGuest(UUID guestId) {
		return countRemoved(OF_GUEST, guestId);
	}

	private int countRemoved(String which, UUID about) {
		return jdbc.sql("SELECT count(*) FROM published_reviews v WHERE v.hidden_at IS NOT NULL AND " + which)
			.param("about", about)
			.query(Integer.class)
			.single();
	}

	List<Review> findOfProperty(UUID propertyId, int page, int size) {
		return find(OF_PROPERTY, propertyId, page, size);
	}

	List<Review> findOfGuest(UUID guestId, int page, int size) {
		return find(OF_GUEST, guestId, page, size);
	}

	private Rating rating(String which, UUID about) {
		return jdbc.sql("SELECT round(avg(v.rating), 1) AS average, count(*) AS count FROM visible_reviews v WHERE " + which)
			.param("about", about)
			.query(Rating.class)
			.single();
	}

	private List<Review> find(String which, UUID about, int page, int size) {
		return jdbc.sql("""
				SELECT v.id, v.rating, v.body AS text, v.created_at AS written_at,
				       split_part(u.full_name, ' ', 1) AS author_name, v.reply
				FROM visible_reviews v
				JOIN properties p ON p.id = v.property_id
				JOIN users u ON u.id = CASE WHEN v.author = 'GUEST' THEN v.guest_id ELSE p.owner_id END
				WHERE %s ORDER BY v.created_at DESC, v.id LIMIT :size OFFSET :offset
				""".formatted(which))
			.param("about", about)
			.param("size", size)
			.param("offset", (long) page * size)
			.query(Review.class)
			.list();
	}

	/** For the owner's bookings that are still ahead. Guests without reviews are left out. */
	List<GuestRating> findGuestRatings(UUID ownerId) {
		return jdbc.sql("""
				SELECT b.id AS booking_id, round(avg(v.rating), 1) AS average, count(*) AS count
				FROM bookings b
				JOIN properties p ON p.id = b.property_id AND p.owner_id = :ownerId
				JOIN visible_reviews v ON v.guest_id = b.guest_id AND v.author = 'HOST'
				WHERE b.status IN ('REQUESTED', 'CONFIRMED', 'CHECKED_IN')
				GROUP BY b.id
				""").param("ownerId", ownerId).query(GuestRating.class).list();
	}

	/** The guest of a booking of this owner's listings. */
	Optional<UUID> findGuest(UUID ownerId, UUID bookingId) {
		return jdbc.sql("""
				SELECT b.guest_id FROM bookings b JOIN properties p ON p.id = b.property_id
				WHERE b.id = :bookingId AND p.owner_id = :ownerId AND b.guest_id IS NOT NULL
				""").param("bookingId", bookingId).param("ownerId", ownerId).query(UUID.class).optional();
	}

}
