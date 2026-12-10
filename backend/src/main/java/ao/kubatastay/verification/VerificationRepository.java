package ao.kubatastay.verification;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import ao.kubatastay.verification.Verification.IdType;
import ao.kubatastay.verification.Verification.Status;

@Repository
class VerificationRepository {

	private static final String SELECT = """
			SELECT v.owner_id, u.full_name AS owner_name, u.email AS owner_email, u.phone AS owner_phone, v.status,
			       v.id_type, v.id_key, v.id_content_type, v.proof_key, v.proof_content_type, v.rejection_reason,
			       v.submitted_at
			FROM host_verifications v JOIN users u ON u.id = v.owner_id
			""";

	private final JdbcClient jdbc;

	VerificationRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	record StoredFile(String key, String contentType) {
	}

	Optional<Verification> find(UUID ownerId) {
		return jdbc.sql(SELECT + "WHERE v.owner_id = :ownerId").param("ownerId", ownerId).query(Verification.class).optional();
	}

	/** Oldest first, so nobody waits longest twice. */
	List<Verification> findByStatus(Status status) {
		return jdbc.sql(SELECT + "WHERE v.status = :status ORDER BY v.submitted_at LIMIT 200")
			.param("status", status.name())
			.query(Verification.class)
			.list();
	}

	/** False unless this is the first request, or the last one was rejected. */
	boolean submit(UUID ownerId, IdType idType, StoredFile id, StoredFile proof, Instant now) {
		return jdbc.sql("""
				INSERT INTO host_verifications (owner_id, status, id_type, id_key, id_content_type, proof_key,
				                                proof_content_type, submitted_at)
				VALUES (:ownerId, 'PENDING', :idType, :idKey, :idContentType, :proofKey, :proofContentType, :now)
				ON CONFLICT (owner_id) DO UPDATE
				SET status = 'PENDING', id_type = excluded.id_type, id_key = excluded.id_key,
				    id_content_type = excluded.id_content_type, proof_key = excluded.proof_key,
				    proof_content_type = excluded.proof_content_type, submitted_at = excluded.submitted_at,
				    rejection_reason = NULL, decided_at = NULL, decided_by = NULL
				WHERE host_verifications.status = 'REJECTED'
				""")
			.param("ownerId", ownerId)
			.param("idType", idType.name())
			.param("idKey", id.key())
			.param("idContentType", id.contentType())
			.param("proofKey", proof.key())
			.param("proofContentType", proof.contentType())
			.param("now", Timestamp.from(now))
			.update() == 1;
	}

	/** False when there is nothing waiting, for example because another admin was faster. */
	boolean approve(UUID ownerId, UUID adminId, Instant now) {
		return decide("status = 'APPROVED'", ownerId, adminId, now, null);
	}

	boolean reject(UUID ownerId, UUID adminId, String reason, Instant now) {
		return decide("status = 'REJECTED', rejection_reason = :reason, id_key = NULL, proof_key = NULL", ownerId, adminId,
				now, reason);
	}

	private boolean decide(String changes, UUID ownerId, UUID adminId, Instant now, String reason) {
		return jdbc.sql("UPDATE host_verifications SET " + changes
				+ ", decided_at = :now, decided_by = :adminId WHERE owner_id = :ownerId AND status = 'PENDING'")
			.param("now", Timestamp.from(now))
			.param("adminId", adminId)
			.param("ownerId", ownerId)
			.param("reason", reason)
			.update() == 1;
	}

}
