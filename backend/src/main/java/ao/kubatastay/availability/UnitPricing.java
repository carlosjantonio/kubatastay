package ao.kubatastay.availability;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Default prices of one unit: a room type, or a whole home when roomTypeId is null. Whole kwanza. */
@Entity
@Table(name = "unit_pricing")
public class UnitPricing {

	@Id
	private UUID id;

	@Column(name = "property_id", nullable = false, updatable = false)
	private UUID propertyId;

	@Column(name = "room_type_id", updatable = false)
	private UUID roomTypeId;

	@Column(name = "base_price", nullable = false)
	private long basePrice;

	@Column(name = "weekend_price")
	private Long weekendPrice;

	@Column(name = "min_stay", nullable = false)
	private int minStay;

	@Column(name = "cleaning_fee", nullable = false)
	private long cleaningFee;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected UnitPricing() {
	}

	public UnitPricing(UUID propertyId, UUID roomTypeId, PricingRequest request) {
		this.id = UUID.randomUUID();
		this.propertyId = propertyId;
		this.roomTypeId = roomTypeId;
		update(request);
	}

	public void update(PricingRequest request) {
		this.basePrice = request.basePrice();
		this.weekendPrice = request.weekendPrice();
		this.minStay = request.minStay() == null ? 1 : request.minStay();
		this.cleaningFee = request.cleaningFee() == null ? 0 : request.cleaningFee();
		this.updatedAt = Instant.now();
	}

	public UUID getPropertyId() {
		return propertyId;
	}

	public UUID getRoomTypeId() {
		return roomTypeId;
	}

	public long getBasePrice() {
		return basePrice;
	}

	public Long getWeekendPrice() {
		return weekendPrice;
	}

	/** The price of the cheapest normal night. */
	public long lowestPrice() {
		return weekendPrice == null ? basePrice : Math.min(basePrice, weekendPrice);
	}

	public int getMinStay() {
		return minStay;
	}

	public long getCleaningFee() {
		return cleaningFee;
	}

}
