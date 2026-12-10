package ao.kubatastay.verification;

import java.time.Instant;
import java.util.UUID;

/** An owner's request to be verified, with the owner's contacts. The keys are null once the files are deleted. */
public record Verification(UUID ownerId, String ownerName, String ownerEmail, String ownerPhone, Status status, IdType idType,
		String idKey, String idContentType, String proofKey, String proofContentType, String rejectionReason,
		Instant submittedAt) {

	public enum Status {

		PENDING, APPROVED, REJECTED

	}

	/** Bilhete de Identidade or passport. */
	public enum IdType {

		BI, PASSPORT

	}

	/** The two files an owner sends. */
	public enum Document {

		ID, PROOF

	}

}
