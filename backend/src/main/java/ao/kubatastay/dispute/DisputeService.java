package ao.kubatastay.dispute;

import java.time.Clock;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ao.kubatastay.booking.Booking;
import ao.kubatastay.booking.BookingLookup;
import ao.kubatastay.booking.BookingStatus;
import ao.kubatastay.common.web.ApiException;
import ao.kubatastay.dispute.Disputes.ForAdmin;
import ao.kubatastay.dispute.Disputes.ForGuest;
import ao.kubatastay.dispute.Disputes.Report;
import ao.kubatastay.dispute.Disputes.ReportRequest;
import ao.kubatastay.notification.Notices;
import ao.kubatastay.property.Property;
import ao.kubatastay.property.PropertyRepository;

/**
 * Guests report a problem on the day they arrive or the day after, which covers
 * 24 hours from check-in. An admin talks to both sides and writes the outcome.
 */
@Service
public class DisputeService {

	/** Also before check-in and after a no-show: the guest may be standing in front of a closed door. */
	private static final Set<BookingStatus> REPORTABLE = EnumSet.of(BookingStatus.CONFIRMED, BookingStatus.CHECKED_IN,
			BookingStatus.COMPLETED, BookingStatus.NO_SHOW);

	private final DisputeRepository disputes;

	private final BookingLookup bookings;

	private final PropertyRepository properties;

	private final Notices notices;

	private final Clock clock;

	DisputeService(DisputeRepository disputes, BookingLookup bookings, PropertyRepository properties, Notices notices,
			Clock clock) {
		this.disputes = disputes;
		this.bookings = bookings;
		this.properties = properties;
		this.notices = notices;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public ForGuest get(UUID guestId, UUID bookingId) {
		Booking booking = mine(guestId, bookingId);
		Report report = disputes.findByBooking(bookingId).orElse(null);
		return new ForGuest(report == null && canReport(booking), report);
	}

	@Transactional
	public ForGuest report(UUID guestId, UUID bookingId, ReportRequest request) {
		Booking booking = mine(guestId, bookingId);
		if (!canReport(booking)) {
			throw ApiException.conflict("dispute.closed", "Problems can be reported on the day of arrival and the day after");
		}
		if (!disputes.add(bookingId, request, clock.instant())) {
			throw ApiException.conflict("dispute.exists", "A problem was already reported for this booking");
		}
		Property property = properties.findById(booking.getPropertyId()).orElseThrow();
		String text = request.description().strip();
		notices.send(property.getOwnerId(), "dispute.opened.host", "/host/bookings", booking.getGuestName(),
				property.getTitle(), text);
		disputes.findAdmins()
			.forEach(admin -> notices.send(admin, "dispute.opened.admin", "/admin/disputes", booking.getGuestName(),
					property.getTitle(), text));
		return get(guestId, bookingId);
	}

	// Admin

	@Transactional(readOnly = true)
	public List<ForAdmin> list(boolean open) {
		return disputes.find(open);
	}

	@Transactional
	public void resolve(UUID adminId, UUID id, String resolution) {
		ForAdmin dispute = disputes.find(id)
			.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "dispute.notFound", "Dispute not found"));
		String outcome = resolution.strip();
		if (!disputes.resolve(id, adminId, outcome, clock.instant())) {
			throw ApiException.conflict("dispute.resolved", "This dispute is already settled");
		}
		notices.send(dispute.guestId(), "dispute.resolved", "/bookings/" + dispute.bookingId(), dispute.propertyTitle(), outcome);
		notices.send(dispute.hostId(), "dispute.resolved", "/host/bookings", dispute.propertyTitle(), outcome);
	}

	private boolean canReport(Booking booking) {
		LocalDate today = LocalDate.now(clock);
		return REPORTABLE.contains(booking.getStatus()) && !today.isBefore(booking.getCheckIn())
				&& !today.isAfter(booking.getCheckIn().plusDays(1));
	}

	private Booking mine(UUID guestId, UUID bookingId) {
		return bookings.find(bookingId)
			.filter(b -> guestId.equals(b.getGuestId()))
			.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "booking.notFound", "Booking not found"));
	}

}
