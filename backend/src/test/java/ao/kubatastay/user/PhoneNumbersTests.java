package ao.kubatastay.user;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PhoneNumbersTests {

	@Test
	void angolanNumbersGetTheCountryCode() {
		assertThat(PhoneNumbers.normalize("923 456 789")).contains("+244923456789");
		assertThat(PhoneNumbers.normalize("00244923456789")).contains("+244923456789");
		assertThat(PhoneNumbers.normalize("+244 923-456-789")).contains("+244923456789");
	}

	@Test
	void foreignNumbersKeepTheirCode() {
		assertThat(PhoneNumbers.normalize("+351 912 345 678")).contains("+351912345678");
	}

	@Test
	void junkIsRejected() {
		assertThat(PhoneNumbers.normalize("12345")).isEmpty();
		assertThat(PhoneNumbers.normalize("abc")).isEmpty();
		assertThat(PhoneNumbers.normalize(null)).isEmpty();
	}

}
