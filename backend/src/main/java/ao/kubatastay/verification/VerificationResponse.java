package ao.kubatastay.verification;

import java.time.Instant;
import java.util.UUID;

import ao.kubatastay.verification.Verification.IdType;
import ao.kubatastay.verification.Verification.Status;

/** For the owner. status is null before anything was sent. */
public record VerificationResponse(Status status, String rejectionReason, Instant submittedAt) {

	/** For an admin. The content types say how to show the two files. */
	public record ForAdmin(UUID ownerId, String ownerName, String ownerEmail, String ownerPhone, Status status,
			IdType idType, String idContentType, String proofContentType, Instant submittedAt) {

		static ForAdmin from(Verification v) {
			return new ForAdmin(v.ownerId(), v.ownerName(), v.ownerEmail(), v.ownerPhone(), v.status(), v.idType(),
					v.idContentType(), v.proofContentType(), v.submittedAt());
		}

	}

}
