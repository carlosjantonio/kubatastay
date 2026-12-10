package ao.kubatastay.property;

/**
 * DRAFT → PENDING_REVIEW → APPROVED, or REJECTED and back to PENDING_REVIEW after
 * changes. Only APPROVED is live; an admin can turn that into PAUSED and back.
 */
public enum ListingStatus {

	DRAFT, PENDING_REVIEW, APPROVED, REJECTED, PAUSED

}
