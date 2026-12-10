package ao.kubatastay.property;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.Set;
import java.util.UUID;

public final class Fixtures {

	public static final byte[] JPEG = { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0x10, 'J', 'F', 'I', 'F' };

	public static final byte[] PNG = { (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A };

	public static final byte[] WEBP = { 'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P' };

	private Fixtures() {
	}

	public static PropertyRequest hotel() {
		return request(PropertyType.HOTEL, null);
	}

	public static PropertyRequest home(Integer maxGuests) {
		return request(PropertyType.HOME, maxGuests);
	}

	public static PropertyRequest request(PropertyType type, Integer maxGuests) {
		return new PropertyRequest(type, "Hotel Baía Azul", "Quartos com vista para a baía de Luanda, perto da Marginal.",
				"Sem festas depois das 22h.", "Luanda", "Luanda", "Ingombota", "Rua Major Kanhangulo 10",
				new BigDecimal("-8.812345"), new BigDecimal("13.234567"), LocalTime.of(14, 0), LocalTime.of(11, 0),
				CancellationPolicy.FLEXIBLE, maxGuests, 2, 1, Set.of(Amenity.WIFI, Amenity.GENERATOR), "923 456 789");
	}

	public static RoomTypeRequest doubleRoom() {
		return new RoomTypeRequest("Duplo", "Cama de casal", 2, "1 cama de casal", 4);
	}

	public static Property readyHotel(UUID ownerId) {
		Property p = new Property(ownerId, hotel());
		p.addRoomType(doubleRoom());
		for (int i = 0; i < Property.MIN_PHOTOS; i++) {
			UUID id = UUID.randomUUID();
			p.addPhoto(id, p.getId() + "/" + id + ".jpg", "image/jpeg", 10);
		}
		return p;
	}

}
