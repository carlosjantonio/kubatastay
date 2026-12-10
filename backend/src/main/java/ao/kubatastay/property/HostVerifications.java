package ao.kubatastay.property;

import java.util.UUID;

/** Whether an admin has checked who an owner is. Implemented by the verification package. */
public interface HostVerifications {

	boolean isVerified(UUID ownerId);

}
