package ao.kubatastay.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Name and the language emails are written in (pt-AO or en). */
public record ProfileRequest(
		@NotBlank @Size(max = 120) String fullName,
		@NotBlank @Pattern(regexp = "pt-AO|en") String locale) {
}
