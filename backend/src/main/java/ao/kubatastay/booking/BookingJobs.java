package ao.kubatastay.booking;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Lets unanswered requests lapse and closes stays after check-out. */
@Component
class BookingJobs {

	private static final Logger log = LoggerFactory.getLogger(BookingJobs.class);

	private static final Limit BATCH = Limit.of(200);

	private final BookingRepository bookings;

	private final BookingService service;

	private final Clock clock;

	BookingJobs(BookingRepository bookings, BookingService service, Clock clock) {
		this.bookings = bookings;
		this.service = service;
		this.clock = clock;
	}

	@Scheduled(fixedDelayString = "PT1M")
	void run() {
		each(bookings.findLapsedRequests(clock.instant(), BATCH), service::expireIfLapsed);
		each(bookings.findFinishedStays(LocalDate.now(clock), BATCH), service::completeIfFinished);
	}

	private void each(List<UUID> ids, Consumer<UUID> action) {
		for (UUID id : ids) {
			try {
				action.accept(id);
			}
			catch (RuntimeException ex) {
				log.error("Scheduled update of booking {} failed", id, ex);
			}
		}
	}

}
