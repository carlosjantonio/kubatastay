package ao.kubatastay.property;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.Set;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Create or update a listing. A draft may be incomplete; what is required to
 * go live is checked when the owner submits it for review.
 */
public record PropertyRequest(
		@NotNull PropertyType type,
		@NotBlank @Size(max = 120) String title,
		@Size(max = 5000) String description,
		@Size(max = 3000) String houseRules,
		@NotBlank @Size(max = 60) String province,
		@NotBlank @Size(max = 80) String city,
		@Size(max = 80) String neighbourhood,
		@Size(max = 200) String address,
		@DecimalMin("-90") @DecimalMax("90") BigDecimal latitude,
		@DecimalMin("-180") @DecimalMax("180") BigDecimal longitude,
		LocalTime checkInFrom,
		LocalTime checkOutUntil,
		CancellationPolicy cancellationPolicy,
		@Min(1) @Max(50) Integer maxGuests,
		@Min(0) @Max(50) Integer bedrooms,
		@Min(0) @Max(50) Integer bathrooms,
		Set<Amenity> amenities,
		@Size(max = 30) String whatsapp) {
}
