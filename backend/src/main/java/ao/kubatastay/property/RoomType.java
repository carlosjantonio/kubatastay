package ao.kubatastay.property;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** A kind of room a hotel or guesthouse sells, e.g. "Double", with how many identical rooms it has. */
@Entity
@Table(name = "room_types")
public class RoomType {

	@Id
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "property_id")
	private Property property;

	@Column(nullable = false)
	private String name;

	@Column(nullable = false)
	private String description;

	@Column(nullable = false)
	private int capacity;

	@Column(nullable = false)
	private String beds;

	@Column(name = "unit_count", nullable = false)
	private int unitCount;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	protected RoomType() {
	}

	RoomType(Property property, RoomTypeRequest request) {
		this.id = UUID.randomUUID();
		this.property = property;
		this.createdAt = Instant.now();
		update(request);
	}

	void update(RoomTypeRequest request) {
		this.name = request.name().trim();
		this.description = request.description() == null ? "" : request.description().trim();
		this.capacity = request.capacity();
		this.beds = request.beds() == null ? "" : request.beds().trim();
		this.unitCount = request.unitCount();
	}

	public UUID getId() {
		return id;
	}

	public String getName() {
		return name;
	}

	public String getDescription() {
		return description;
	}

	public int getCapacity() {
		return capacity;
	}

	public String getBeds() {
		return beds;
	}

	public int getUnitCount() {
		return unitCount;
	}

	Instant getCreatedAt() {
		return createdAt;
	}

}
