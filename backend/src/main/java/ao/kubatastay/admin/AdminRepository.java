package ao.kubatastay.admin;

import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import ao.kubatastay.admin.AdminViews.BookingRow;
import ao.kubatastay.admin.AdminViews.Overview;
import ao.kubatastay.admin.AdminViews.OwnerRow;
import ao.kubatastay.admin.AdminViews.Page;
import ao.kubatastay.booking.BookingStatus;

/** Read-only queries over several features at once. */
@Repository
public class AdminRepository {

	static final int PAGE_SIZE = 20;

	private static final String OWNERS = """
			FROM users u
			WHERE EXISTS (SELECT 1 FROM user_roles r WHERE r.user_id = u.id AND r.role IN ('HOST', 'PROPERTY_MANAGER'))
			  AND strpos(lower(concat_ws(' ', u.full_name, u.email, u.phone)), lower(:q)) > 0
			""";

	private static final String BOOKINGS = """
			FROM bookings b
			JOIN properties p ON p.id = b.property_id
			JOIN users h ON h.id = p.owner_id
			WHERE (CAST(:status AS text) IS NULL OR b.status = CAST(:status AS text))
			  AND strpos(lower(concat_ws(' ', b.guest_name, b.guest_email, b.guest_phone, p.title, h.full_name, h.email,
			                             h.phone)), lower(:q)) > 0
			""";

	private final JdbcClient jdbc;

	AdminRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	Overview overview() {
		return jdbc.sql("""
				SELECT (SELECT count(*) FROM properties WHERE status = 'PENDING_REVIEW') AS pending_listings,
				       (SELECT count(*) FROM host_verifications WHERE status = 'PENDING') AS pending_verifications,
				       (SELECT count(*) FROM disputes WHERE resolved_at IS NULL) AS open_disputes
				""").query(Overview.class).single();
	}

	Page<OwnerRow> owners(String q, int page) {
		int total = jdbc.sql("SELECT count(*) " + OWNERS).param("q", q).query(Integer.class).single();
		List<OwnerRow> items = jdbc.sql("""
				SELECT u.id, u.full_name AS name, u.email, u.phone, u.created_at AS joined_at,
				       (SELECT v.status FROM host_verifications v WHERE v.owner_id = u.id) AS verification,
				       (SELECT t.ends_on FROM owner_trials t WHERE t.owner_id = u.id) AS trial_ends_on,
				       (SELECT count(*) FROM properties p WHERE p.owner_id = u.id AND p.status = 'APPROVED') AS live_listings,
				       (SELECT count(*) FROM bookings b JOIN properties p ON p.id = b.property_id
				        WHERE p.owner_id = u.id AND b.status <> 'CANCELLED'
				          AND b.confirmed_at >= date_trunc('month', now(), 'Africa/Luanda')) AS confirmed_this_month
				""" + OWNERS + " ORDER BY u.created_at DESC, u.id LIMIT :size OFFSET :offset")
			.param("q", q)
			.param("size", PAGE_SIZE)
			.param("offset", (long) page * PAGE_SIZE)
			.query(OwnerRow.class)
			.list();
		return new Page<>(total, page, PAGE_SIZE, items);
	}

	Page<BookingRow> bookings(String q, BookingStatus status, int page) {
		String wanted = status == null ? null : status.name();
		int total = jdbc.sql("SELECT count(*) " + BOOKINGS)
			.param("q", q)
			.param("status", wanted)
			.query(Integer.class)
			.single();
		List<BookingRow> items = jdbc.sql("""
				SELECT b.id, b.status, b.source, p.id AS property_id, p.title AS property_title, p.city, b.check_in,
				       b.check_out, b.rooms, b.guests, b.total, b.reason, b.cancelled_by, b.created_at, b.guest_name,
				       b.guest_phone, b.guest_email, h.full_name AS host_name, h.phone AS host_phone, h.email AS host_email,
				       EXISTS (SELECT 1 FROM disputes d WHERE d.booking_id = b.id) AS disputed
				""" + BOOKINGS + " ORDER BY b.created_at DESC, b.id LIMIT :size OFFSET :offset")
			.param("q", q)
			.param("status", wanted)
			.param("size", PAGE_SIZE)
			.param("offset", (long) page * PAGE_SIZE)
			.query(BookingRow.class)
			.list();
		return new Page<>(total, page, PAGE_SIZE, items);
	}

}
