package ao.kubatastay.property;

import java.util.UUID;

/** A listing went live. Sent inside the transaction that approves it. */
public record ListingApproved(UUID ownerId, UUID propertyId) {
}
