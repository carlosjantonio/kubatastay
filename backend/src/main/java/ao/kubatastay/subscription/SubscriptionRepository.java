package ao.kubatastay.subscription;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import ao.kubatastay.subscription.SubscriptionResponse.Usage;

@Repository
class SubscriptionRepository {

	private final JdbcClient jdbc;

	SubscriptionRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** Does nothing for an owner who already had a trial. */
	void startTrial(UUID ownerId, LocalDate startedOn, LocalDate endsOn) {
		jdbc.sql("""
				INSERT INTO owner_trials (owner_id, started_on, ends_on) VALUES (:ownerId, :startedOn, :endsOn)
				ON CONFLICT (owner_id) DO NOTHING
				""").param("ownerId", ownerId).param("startedOn", startedOn).param("endsOn", endsOn).update();
	}

	Optional<LocalDate> findTrialEnd(UUID ownerId) {
		return jdbc.sql("SELECT ends_on FROM owner_trials WHERE owner_id = :ownerId")
			.param("ownerId", ownerId)
			.query(LocalDate.class)
			.optional();
	}

	/** False when the owner has no trial yet. */
	boolean changeTrialEnd(UUID ownerId, LocalDate endsOn, UUID adminId) {
		return jdbc.sql("UPDATE owner_trials SET ends_on = :endsOn, changed_by = :adminId WHERE owner_id = :ownerId")
			.param("endsOn", endsOn)
			.param("adminId", adminId)
			.param("ownerId", ownerId)
			.update() == 1;
	}

	Usage findUsage(UUID ownerId, Instant from, Instant until) {
		return jdbc.sql("""
				SELECT (SELECT count(*) FROM properties WHERE owner_id = :ownerId AND status = 'APPROVED') AS live_listings,
				       count(*) AS confirmed_bookings, coalesce(sum(b.total), 0) AS confirmed_total
				FROM bookings b JOIN properties p ON p.id = b.property_id
				WHERE p.owner_id = :ownerId AND b.status <> 'CANCELLED'
				  AND b.confirmed_at >= :from AND b.confirmed_at < :until
				""")
			.param("ownerId", ownerId)
			.param("from", java.sql.Timestamp.from(from))
			.param("until", java.sql.Timestamp.from(until))
			.query(Usage.class)
			.single();
	}

}
