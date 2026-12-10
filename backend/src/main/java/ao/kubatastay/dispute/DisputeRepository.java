package ao.kubatastay.dispute;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import ao.kubatastay.dispute.Disputes.ForAdmin;
import ao.kubatastay.dispute.Disputes.Report;
import ao.kubatastay.dispute.Disputes.ReportRequest;

@Repository
class DisputeRepository {

	private static final String FOR_ADMIN = """
			SELECT d.id, d.category, d.description, d.opened_at, d.resolution, d.resolved_at, b.id AS booking_id,
			       b.status AS booking_status, b.check_in, b.check_out, b.total, p.id AS property_id,
			       p.title AS property_title, p.status AS property_status, b.guest_id, b.guest_name, b.guest_phone,
			       b.guest_email, h.id AS host_id, h.full_name AS host_name, h.phone AS host_phone, h.email AS host_email
			FROM disputes d
			JOIN bookings b ON b.id = d.booking_id
			JOIN properties p ON p.id = b.property_id
			JOIN users h ON h.id = p.owner_id
			""";

	private final JdbcClient jdbc;

	DisputeRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	Optional<Report> findByBooking(UUID bookingId) {
		return jdbc.sql("""
				SELECT category, description, opened_at, resolution, resolved_at FROM disputes WHERE booking_id = :bookingId
				""").param("bookingId", bookingId).query(Report.class).optional();
	}

	/** False when this booking already has one. */
	boolean add(UUID bookingId, ReportRequest request, Instant now) {
		return jdbc.sql("""
				INSERT INTO disputes (id, booking_id, category, description, opened_at)
				VALUES (:id, :bookingId, :category, :description, :now) ON CONFLICT (booking_id) DO NOTHING
				""")
			.param("id", UUID.randomUUID())
			.param("bookingId", bookingId)
			.param("category", request.category().name())
			.param("description", request.description().strip())
			.param("now", Timestamp.from(now))
			.update() == 1;
	}

	/** Open ones oldest first; settled ones newest first. */
	List<ForAdmin> find(boolean open) {
		return jdbc.sql(FOR_ADMIN + (open ? "WHERE d.resolved_at IS NULL ORDER BY d.opened_at"
				: "WHERE d.resolved_at IS NOT NULL ORDER BY d.resolved_at DESC") + " LIMIT 200").query(ForAdmin.class).list();
	}

	Optional<ForAdmin> find(UUID id) {
		return jdbc.sql(FOR_ADMIN + "WHERE d.id = :id").param("id", id).query(ForAdmin.class).optional();
	}

	/** False when another admin was faster. */
	boolean resolve(UUID id, UUID adminId, String resolution, Instant now) {
		return jdbc.sql("""
				UPDATE disputes SET resolution = :resolution, resolved_at = :now, resolved_by = :adminId
				WHERE id = :id AND resolved_at IS NULL
				""")
			.param("resolution", resolution)
			.param("now", Timestamp.from(now))
			.param("adminId", adminId)
			.param("id", id)
			.update() == 1;
	}

	List<UUID> findAdmins() {
		return jdbc.sql("SELECT user_id FROM user_roles WHERE role = 'ADMIN'").query(UUID.class).list();
	}

}
