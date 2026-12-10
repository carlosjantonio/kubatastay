package ao.kubatastay.subscription;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import ao.kubatastay.property.ListingApproved;
import ao.kubatastay.subscription.SubscriptionResponse.Status;
import ao.kubatastay.subscription.SubscriptionResponse.Usage;

/** When the trial starts and ends, with a mocked repository; no database. */
class SubscriptionServiceTests {

	final SubscriptionRepository subscriptions = mock();

	final UUID owner = UUID.randomUUID();

	@BeforeEach
	void usage() {
		when(subscriptions.findUsage(any(), any(), any())).thenReturn(new Usage(1, 4, 340_000));
	}

	private SubscriptionService at(String instant) {
		return new SubscriptionService(subscriptions, Clock.fixed(Instant.parse(instant), ZoneId.of("Africa/Luanda")), 3);
	}

	@Test
	void aTrialLastsThreeMonthsFromTheDayInLuanda() {
		// Already the 11th in Luanda
		at("2026-12-10T23:30:00Z").on(new ListingApproved(owner, UUID.randomUUID()));
		verify(subscriptions).startTrial(owner, LocalDate.of(2026, 12, 11), LocalDate.of(2027, 3, 11));
	}

	@Test
	void theLastDayIsStillFree() {
		when(subscriptions.findTrialEnd(owner)).thenReturn(Optional.of(LocalDate.of(2027, 3, 11)));
		SubscriptionResponse before = at("2027-03-01T12:00:00Z").get(owner);
		assertThat(before.status()).isEqualTo(Status.TRIAL);
		assertThat(before.daysLeft()).isEqualTo(10);
		SubscriptionResponse last = at("2027-03-11T22:59:00Z").get(owner);
		assertThat(last.status()).isEqualTo(Status.TRIAL);
		assertThat(last.daysLeft()).isZero();
		SubscriptionResponse after = at("2027-03-11T23:00:00Z").get(owner);
		assertThat(after.status()).isEqualTo(Status.TRIAL_ENDED);
		assertThat(after.daysLeft()).isZero();
	}

	@Test
	void noTrialBeforeTheFirstLiveListing() {
		when(subscriptions.findTrialEnd(owner)).thenReturn(Optional.empty());
		SubscriptionResponse none = at("2026-12-31T23:30:00Z").get(owner);
		assertThat(none.status()).isEqualTo(Status.NOT_STARTED);
		assertThat(none.trialEndsOn()).isNull();
		assertThat(none.usage().confirmedBookings()).isEqualTo(4);
		// January has begun in Luanda
		verify(subscriptions).findUsage(owner, Instant.parse("2026-12-31T23:00:00Z"), Instant.parse("2027-01-31T23:00:00Z"));
	}

}
