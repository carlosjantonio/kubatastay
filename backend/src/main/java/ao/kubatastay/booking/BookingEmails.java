package ao.kubatastay.booking;

import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.MessageSource;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import ao.kubatastay.notification.EmailSender;
import ao.kubatastay.property.Property;
import ao.kubatastay.property.PropertyRepository;
import ao.kubatastay.property.RoomType;
import ao.kubatastay.user.User;
import ao.kubatastay.user.UserRepository;

/**
 * Writes the booking emails, in the reader's language. They go out after the
 * change is saved and in the background, so a slow mail server delays nobody.
 */
@Component
class BookingEmails {

	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

	private static final DateTimeFormatter MOMENT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
		.withZone(ZoneId.of("Africa/Luanda"));

	private static final Locale PORTUGUESE = Locale.forLanguageTag("pt-AO");

	private final BookingRepository bookings;

	private final PropertyRepository properties;

	private final UserRepository users;

	private final EmailSender email;

	private final MessageSource messages;

	private final String frontendUrl;

	BookingEmails(BookingRepository bookings, PropertyRepository properties, UserRepository users, EmailSender email,
			MessageSource messages, @Value("${kubatastay.frontend-url}") String frontendUrl) {
		this.bookings = bookings;
		this.properties = properties;
		this.users = users;
		this.email = email;
		this.messages = messages;
		this.frontendUrl = frontendUrl;
	}

	@Async
	@TransactionalEventListener
	@Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
	public void on(BookingEvent event) {
		Booking b = bookings.findById(event.bookingId()).orElseThrow();
		Property p = properties.findById(b.getPropertyId()).orElseThrow();
		User host = users.findById(p.getOwnerId()).orElseThrow();
		switch (event.type()) {
			case REQUESTED -> {
				toHost("requested", b, p, host);
				toGuest("requested", b, p, host);
			}
			case CONFIRMED -> {
				toHost("confirmed", b, p, host);
				toGuest("confirmed", b, p, host);
			}
			case DECLINED -> toGuest("declined", b, p, host);
			case EXPIRED -> toGuest("expired", b, p, host);
			case CANCELLED_BY_GUEST -> toHost("cancelled", b, p, host);
			case CANCELLED_BY_HOST -> toGuest("cancelled", b, p, host);
			case COMPLETED -> {
				// Both are invited to review; a guest the owner wrote down has no account to do it with
				if (b.getGuestId() != null) {
					toHost("completed", b, p, host);
					toGuest("completed", b, p, host);
				}
			}
		}
	}

	private void toHost(String kind, Booking b, Property p, User host) {
		Locale locale = Locale.forLanguageTag(host.getLocale());
		List<String> lines = details(b, p, locale);
		lines.add(text(locale, "guest", b.getGuestName()));
		if (b.isContactShared() && b.getGuestPhone() != null) {
			lines.add(text(locale, "phone", b.getGuestPhone()));
		}
		if (!b.getMessage().isEmpty()) {
			lines.add(text(locale, "message", b.getMessage()));
		}
		send(host.getEmail(), host.getFullName(), kind + ".host", b, p, locale, lines, frontendUrl + "/host/bookings");
	}

	private void toGuest(String kind, Booking b, Property p, User host) {
		if (b.getGuestEmail() == null) {
			return;
		}
		UUID guestId = b.getGuestId();
		Locale locale = guestId == null ? PORTUGUESE
				: users.findById(guestId).map(u -> Locale.forLanguageTag(u.getLocale())).orElse(PORTUGUESE);
		List<String> lines = details(b, p, locale);
		if (kind.equals("confirmed")) {
			lines.add(text(locale, "address", p.getAddress()));
			lines.add(text(locale, "host", host.getFullName(), host.getPhone()));
			lines.add("");
			lines.add(text(locale, "payOnArrival"));
		}
		// A guest the owner wrote down has no account to open the booking with
		send(b.getGuestEmail(), b.getGuestName(), kind + ".guest", b, p, locale, lines,
				guestId == null ? null : frontendUrl + "/bookings/" + b.getId());
	}

	private List<String> details(Booking b, Property p, Locale locale) {
		List<String> lines = new ArrayList<>();
		lines.add(p.getTitle() + ", " + p.getCity());
		p.findRoomType(b.getRoomTypeId())
			.map(RoomType::getName)
			.ifPresent(name -> lines.add(text(locale, "rooms", String.valueOf(b.getRooms()), name)));
		lines.add(text(locale, "dates", day(b.getCheckIn()), day(b.getCheckOut()),
				String.valueOf(ChronoUnit.DAYS.between(b.getCheckIn(), b.getCheckOut()))));
		lines.add(text(locale, "guests", String.valueOf(b.getGuests())));
		lines.add(text(locale, "total", kwanza(b.getTotal())));
		if (b.getReason() != null) {
			lines.add(text(locale, "reason", b.getReason()));
		}
		return lines;
	}

	private void send(String to, String name, String key, Booking b, Property p, Locale locale, List<String> details,
			String link) {
		String subject = text(locale, key + ".subject", p.getTitle(), b.getGuestName());
		StringBuilder body = new StringBuilder(text(locale, "hello", name)).append("\n\n")
			.append(text(locale, key + ".intro", p.getTitle(), b.getGuestName(),
					b.getExpiresAt() == null ? "" : MOMENT.format(b.getExpiresAt())))
			.append("\n\n")
			.append(String.join("\n", details));
		if (link != null) {
			body.append("\n\n").append(text(locale, "open", link));
		}
		email.send(to, subject, body.append("\n\nKubata Stay\n").toString());
	}

	private String text(Locale locale, String key, Object... args) {
		return messages.getMessage("email.booking." + key, args, locale);
	}

	private static String day(LocalDate date) {
		return DAY.format(date);
	}

	private static String kwanza(long amount) {
		return NumberFormat.getIntegerInstance(Locale.US).format(amount).replace(',', ' ') + " Kz";
	}

}
