package ao.kubatastay.user;

import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Normalises phone numbers to E.164. A 9-digit number is taken as Angolan
 * (+244); anything else must already carry its country code.
 */
public final class PhoneNumbers {

	private static final Pattern E164 = Pattern.compile("\\+[1-9][0-9]{7,14}");

	private PhoneNumbers() {
	}

	public static Optional<String> normalize(String raw) {
		if (raw == null) {
			return Optional.empty();
		}
		String digits = raw.replaceAll("[\\s().-]", "");
		if (digits.startsWith("00")) {
			digits = "+" + digits.substring(2);
		}
		if (digits.matches("9[0-9]{8}")) {
			digits = "+244" + digits;
		}
		return E164.matcher(digits).matches() ? Optional.of(digits) : Optional.empty();
	}

}
