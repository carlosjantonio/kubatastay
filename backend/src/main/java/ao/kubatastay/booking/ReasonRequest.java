package ao.kubatastay.booking;

import jakarta.validation.constraints.Size;

/** An optional explanation the other side will read. */
public record ReasonRequest(@Size(max = 500) String reason) {
}
