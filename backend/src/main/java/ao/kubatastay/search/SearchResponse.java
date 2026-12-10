package ao.kubatastay.search;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import ao.kubatastay.property.PropertyType;

/** One page of results, cheapest first; total counts all pages. */
public record SearchResponse(String currency, int total, int page, int size, List<Result> results) {

	/**
	 * rooms is how many of the room type the guests need, and nightlyPrice is for
	 * all of them. stayTotal, with the cleaning fee, is given when dates are.
	 * Prices are null when the owner has set none, and rating without reviews.
	 */
	public record Result(UUID id, PropertyType type, String title, String neighbourhood, String city, String province,
			BigDecimal approxLatitude, BigDecimal approxLongitude, String photoUrl, UUID roomTypeId, String roomName,
			int rooms, Long nightlyPrice, Long stayTotal, BigDecimal rating, int reviewCount) {
	}

}
