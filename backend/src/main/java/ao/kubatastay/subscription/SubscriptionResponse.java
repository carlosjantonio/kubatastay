package ao.kubatastay.subscription;

import java.time.LocalDate;

/**
 * What an owner pays and uses. There are no paid plans yet (phase 2), so it is
 * about the free trial. trialEndsOn is the last free day; it and daysLeft are
 * null until the trial starts.
 */
public record SubscriptionResponse(Status status, LocalDate trialEndsOn, Long daysLeft, Usage usage) {

	public enum Status {

		NOT_STARTED, TRIAL, TRIAL_ENDED

	}

	/** What plans will be limited by: live listings, and bookings confirmed this month and not cancelled. */
	public record Usage(int liveListings, int confirmedBookings, long confirmedTotal) {
	}

}
