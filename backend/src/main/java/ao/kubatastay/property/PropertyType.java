package ao.kubatastay.property;

public enum PropertyType {

	HOTEL, GUESTHOUSE, HOME;

	/** Hotels and guesthouses sell room types; a home is booked whole. */
	public boolean sellsRooms() {
		return this != HOME;
	}

}
