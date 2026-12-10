package ao.kubatastay.property;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RoomTypeRequest(
		@NotBlank @Size(max = 80) String name,
		@Size(max = 2000) String description,
		@Min(1) @Max(20) int capacity,
		@Size(max = 120) String beds,
		@Min(1) @Max(1000) int unitCount) {
}
