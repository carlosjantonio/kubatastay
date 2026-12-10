package ao.kubatastay.search;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ao.kubatastay.availability.CalendarService;
import ao.kubatastay.availability.CalendarService.Candidate;
import ao.kubatastay.availability.CalendarService.Offer;
import ao.kubatastay.availability.CalendarService.OfferFilter;
import ao.kubatastay.common.web.ApiException;
import ao.kubatastay.search.SearchRepository.Row;
import ao.kubatastay.search.SearchResponse.Result;

/**
 * The database narrows by place and type; CalendarService prices what is left,
 * so a search and the listing page always agree on price and free nights.
 */
@Service
public class SearchService {

	private final SearchRepository listings;

	private final CalendarService calendar;

	SearchService(SearchRepository listings, CalendarService calendar) {
		this.listings = listings;
		this.calendar = calendar;
	}

	@Transactional(readOnly = true)
	public SearchResponse search(SearchRequest request) {
		if (request.minPrice() != null && request.maxPrice() != null && request.minPrice() > request.maxPrice()) {
			throw ApiException.badRequest("search.price.invalid", "The lowest price is above the highest");
		}
		List<Row> rows = listings.findLive(placeParts(request.q()), request.type());
		Map<UUID, Offer> offers = calendar.cheapestOffers(
				rows.stream().map(r -> new Candidate(r.propertyId(), r.roomTypeId(), r.unitCount(), r.capacity())).toList(),
				new OfferFilter(request.checkIn(), request.checkOut(), request.guests(), request.minPrice(),
						request.maxPrice()));
		// One row per listing: the unit of its offer. The sort is stable, so equal prices stay newest first.
		List<Result> results = rows.stream()
			.filter(r -> offers.containsKey(r.propertyId())
					&& Objects.equals(offers.get(r.propertyId()).roomTypeId(), r.roomTypeId()))
			.map(r -> result(r, offers.get(r.propertyId())))
			.sorted(Comparator.comparing(Result::nightlyPrice, Comparator.nullsLast(Comparator.naturalOrder())))
			.toList();
		return new SearchResponse(CalendarService.CURRENCY, results.size(), request.page(), request.size(),
				results.stream().skip((long) request.page() * request.size()).limit(request.size()).toList());
	}

	/** "Talatona, Luanda" looks for both parts. */
	private static List<String> placeParts(String q) {
		return q == null ? List.of() : Arrays.stream(q.split(",")).map(String::strip).filter(p -> !p.isEmpty()).toList();
	}

	private static Result result(Row r, Offer offer) {
		return new Result(r.propertyId(), r.type(), r.title(), r.neighbourhood(), r.city(), r.province(),
				r.approxLatitude(), r.approxLongitude(),
				r.photoId() == null ? null : "/api/v1/public/photos/" + r.photoId(), r.roomTypeId(), r.roomName(),
				offer.rooms(), offer.nightlyPrice(), offer.total(), r.rating(), r.reviewCount());
	}

}
