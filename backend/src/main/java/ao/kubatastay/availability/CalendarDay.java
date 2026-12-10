package ao.kubatastay.availability;

import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** One night whose price or availability the owner changed. A null field keeps the default. */
@Entity
@Table(name = "calendar_days")
public class CalendarDay {

	@Id
	private UUID id;

	@Column(name = "property_id", nullable = false, updatable = false)
	private UUID propertyId;

	@Column(name = "room_type_id", updatable = false)
	private UUID roomTypeId;

	@Column(nullable = false, updatable = false)
	private LocalDate day;

	private Long price;

	@Column(name = "available_units")
	private Integer availableUnits;

	protected CalendarDay() {
	}

	public CalendarDay(UUID propertyId, UUID roomTypeId, LocalDate day, Long price, Integer availableUnits) {
		this.id = UUID.randomUUID();
		this.propertyId = propertyId;
		this.roomTypeId = roomTypeId;
		this.day = day;
		this.price = price;
		this.availableUnits = availableUnits;
	}

	public UUID getPropertyId() {
		return propertyId;
	}

	public UUID getRoomTypeId() {
		return roomTypeId;
	}

	public LocalDate getDay() {
		return day;
	}

	public Long getPrice() {
		return price;
	}

	public Integer getAvailableUnits() {
		return availableUnits;
	}

}
