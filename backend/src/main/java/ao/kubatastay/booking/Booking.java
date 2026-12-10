package ao.kubatastay.booking;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import ao.kubatastay.common.web.ApiException;
import ao.kubatastay.property.CancellationPolicy;
import ao.kubatastay.property.Property;
import ao.kubatastay.user.User;

/** A stay, from request to check-out. Each method is one allowed step between states. */
@Entity
@Table(name = "bookings")
public class Booking {

	public enum Party {

		GUEST, HOST

	}

	@Id
	private UUID id;

	@Column(name = "property_id", nullable = false, updatable = false)
	private UUID propertyId;

	@Column(name = "room_type_id", updatable = false)
	private UUID roomTypeId;

	@Column(name = "guest_id", updatable = false)
	private UUID guestId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false)
	private BookingSource source;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private BookingStatus status;

	@Column(name = "guest_name", nullable = false)
	private String guestName;

	@Column(name = "guest_phone")
	private String guestPhone;

	@Column(name = "guest_email")
	private String guestEmail;

	@Column(name = "check_in", nullable = false, updatable = false)
	private LocalDate checkIn;

	@Column(name = "check_out", nullable = false, updatable = false)
	private LocalDate checkOut;

	@Column(nullable = false, updatable = false)
	private int rooms;

	@Column(nullable = false, updatable = false)
	private int guests;

	@Column(nullable = false, updatable = false)
	private long total;

	@Enumerated(EnumType.STRING)
	@Column(name = "cancellation_policy", nullable = false, updatable = false)
	private CancellationPolicy cancellationPolicy;

	@Column(nullable = false)
	private String message;

	private String reason;

	@Enumerated(EnumType.STRING)
	@Column(name = "cancelled_by")
	private Party cancelledBy;

	@Column(name = "expires_at", updatable = false)
	private Instant expiresAt;

	@Column(name = "confirmed_at")
	private Instant confirmedAt;

	@Column(name = "completed_at")
	private Instant completedAt;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected Booking() {
	}

	private Booking(Property property, UUID roomTypeId, LocalDate checkIn, LocalDate checkOut, int rooms, int guests,
			long total, Instant now) {
		this.id = UUID.randomUUID();
		this.propertyId = property.getId();
		this.roomTypeId = roomTypeId;
		this.checkIn = checkIn;
		this.checkOut = checkOut;
		this.rooms = rooms;
		this.guests = guests;
		this.total = total;
		this.cancellationPolicy = property.getCancellationPolicy();
		this.createdAt = now;
		this.updatedAt = now;
	}

	/** A guest asks; the owner has until expiresAt to answer. */
	static Booking requested(Property property, User guest, BookingRequest request, long total, Instant now,
			Instant expiresAt) {
		Booking b = new Booking(property, request.roomTypeId(), request.checkIn(), request.checkOut(), request.rooms(),
				request.guests(), total, now);
		b.guestId = guest.getId();
		b.source = BookingSource.APP;
		b.status = BookingStatus.REQUESTED;
		b.guestName = guest.getFullName();
		b.guestPhone = guest.getPhone();
		b.guestEmail = guest.getEmail();
		b.message = request.message() == null ? "" : request.message().trim();
		b.expiresAt = expiresAt;
		return b;
	}

	/** The owner writes down a booking agreed elsewhere; it is confirmed at once. */
	static Booking logged(Property property, LoggedBookingRequest request, String phone, long total, Instant now) {
		Booking b = new Booking(property, request.roomTypeId(), request.checkIn(), request.checkOut(), request.rooms(),
				request.guests(), total, now);
		b.source = request.source();
		b.status = BookingStatus.CONFIRMED;
		b.confirmedAt = now;
		b.guestName = request.guestName().trim();
		b.guestPhone = phone;
		b.guestEmail = request.guestEmail() == null || request.guestEmail().isBlank() ? null : request.guestEmail().trim();
		b.message = request.note() == null ? "" : request.note().trim();
		return b;
	}

	void confirm(Instant now) {
		requireOpenRequest(now);
		status = BookingStatus.CONFIRMED;
		confirmedAt = now;
	}

	void decline(String reason, Instant now) {
		requireOpenRequest(now);
		status = BookingStatus.DECLINED;
		this.reason = trimToNull(reason);
	}

	void expire() {
		require(status == BookingStatus.REQUESTED);
		status = BookingStatus.EXPIRED;
	}

	/** Guests can also withdraw a request. Owners decline those instead. */
	void cancel(Party by, String reason) {
		require(status == BookingStatus.CONFIRMED || (by == Party.GUEST && status == BookingStatus.REQUESTED));
		status = BookingStatus.CANCELLED;
		cancelledBy = by;
		this.reason = trimToNull(reason);
	}

	void checkIn(LocalDate today) {
		require(status == BookingStatus.CONFIRMED);
		requireArrivalDay(today);
		status = BookingStatus.CHECKED_IN;
	}

	void noShow(LocalDate today) {
		require(status == BookingStatus.CONFIRMED);
		requireArrivalDay(today);
		status = BookingStatus.NO_SHOW;
	}

	void complete(Instant now) {
		require(status == BookingStatus.CHECKED_IN);
		status = BookingStatus.COMPLETED;
		completedAt = now;
	}

	private void requireOpenRequest(Instant now) {
		// The expiry job runs every minute, so a lapsed request can still say REQUESTED.
		if (status == BookingStatus.EXPIRED || (status == BookingStatus.REQUESTED && !now.isBefore(expiresAt))) {
			throw ApiException.conflict("booking.expired", "The request has expired");
		}
		require(status == BookingStatus.REQUESTED);
	}

	private void requireArrivalDay(LocalDate today) {
		if (today.isBefore(checkIn)) {
			throw ApiException.conflict("booking.tooEarly", "The stay has not started yet");
		}
	}

	private static void require(boolean allowed) {
		if (!allowed) {
			throw ApiException.conflict("booking.status.changed", "The booking's status does not allow this");
		}
	}

	private static String trimToNull(String text) {
		return text == null || text.isBlank() ? null : text.trim();
	}

	@PreUpdate
	void touch() {
		this.updatedAt = Instant.now();
	}

	/** Once confirmed, guest and owner may see each other's contacts and the address. */
	public boolean isContactShared() {
		return status == BookingStatus.CONFIRMED || status == BookingStatus.CHECKED_IN
				|| status == BookingStatus.COMPLETED || status == BookingStatus.NO_SHOW;
	}

	public UUID getId() {
		return id;
	}

	public UUID getPropertyId() {
		return propertyId;
	}

	public UUID getRoomTypeId() {
		return roomTypeId;
	}

	public UUID getGuestId() {
		return guestId;
	}

	public BookingSource getSource() {
		return source;
	}

	public BookingStatus getStatus() {
		return status;
	}

	public String getGuestName() {
		return guestName;
	}

	public String getGuestPhone() {
		return guestPhone;
	}

	public String getGuestEmail() {
		return guestEmail;
	}

	public LocalDate getCheckIn() {
		return checkIn;
	}

	public LocalDate getCheckOut() {
		return checkOut;
	}

	public int getRooms() {
		return rooms;
	}

	public int getGuests() {
		return guests;
	}

	public long getTotal() {
		return total;
	}

	public CancellationPolicy getCancellationPolicy() {
		return cancellationPolicy;
	}

	public String getMessage() {
		return message;
	}

	public String getReason() {
		return reason;
	}

	public Party getCancelledBy() {
		return cancelledBy;
	}

	public Instant getExpiresAt() {
		return expiresAt;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

}
