package ao.kubatastay.subscription;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ao.kubatastay.common.web.ApiException;
import ao.kubatastay.notification.Notices;
import ao.kubatastay.property.ListingApproved;
import ao.kubatastay.subscription.SubscriptionResponse.Status;
import ao.kubatastay.subscription.SubscriptionResponse.Usage;

/**
 * The free trial of each owner. Nothing is blocked when it ends, because there
 * is no way to pay yet; that comes with the plans in phase 2.
 */
@Service
public class SubscriptionService {

	private final SubscriptionRepository subscriptions;

	private final Clock clock;

	private final int trialMonths;

	private final Notices notices;

	SubscriptionService(SubscriptionRepository subscriptions, Clock clock, Notices notices,
			@Value("${kubatastay.subscription.trial-months}") int trialMonths) {
		this.subscriptions = subscriptions;
		this.clock = clock;
		this.trialMonths = trialMonths;
		this.notices = notices;
	}

	/** The trial starts with the first live listing, so waiting for approval costs the owner no free days. */
	@EventListener
	@Transactional
	public void on(ListingApproved event) {
		LocalDate today = LocalDate.now(clock);
		subscriptions.startTrial(event.ownerId(), today, today.plusMonths(trialMonths));
	}

	@Transactional(readOnly = true)
	public SubscriptionResponse get(UUID ownerId) {
		LocalDate today = LocalDate.now(clock);
		LocalDate month = today.withDayOfMonth(1);
		Usage usage = subscriptions.findUsage(ownerId, startOf(month), startOf(month.plusMonths(1)));
		return subscriptions.findTrialEnd(ownerId)
			.map(end -> new SubscriptionResponse(today.isAfter(end) ? Status.TRIAL_ENDED : Status.TRIAL, end,
					Math.max(0, ChronoUnit.DAYS.between(today, end)), usage))
			.orElseGet(() -> new SubscriptionResponse(Status.NOT_STARTED, null, null, usage));
	}

	/** For owners who get longer, or whose trial an admin starts over. */
	@Transactional
	public void changeTrialEnd(UUID adminId, UUID ownerId, LocalDate endsOn) {
		LocalDate today = LocalDate.now(clock);
		if (endsOn.isBefore(today) || endsOn.isAfter(today.plusYears(2))) {
			throw ApiException.badRequest("subscription.trial.date", "Choose a day from today up to two years ahead");
		}
		if (!subscriptions.changeTrialEnd(ownerId, endsOn, adminId)) {
			throw ApiException.conflict("subscription.trial.notStarted", "The trial starts with the first live listing");
		}
		notices.send(ownerId, "trial.changed", "/host", DateTimeFormatter.ofPattern("dd/MM/yyyy").format(endsOn));
	}

	private Instant startOf(LocalDate day) {
		return day.atStartOfDay(clock.getZone()).toInstant();
	}

}
