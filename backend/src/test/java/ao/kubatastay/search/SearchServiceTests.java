package ao.kubatastay.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import ao.kubatastay.availability.CalendarService;
import ao.kubatastay.availability.CalendarService.Offer;
import ao.kubatastay.common.web.ApiException;
import ao.kubatastay.property.PropertyType;
import ao.kubatastay.search.SearchRepository.Row;

/** Ordering, paging and the place text, with listings and prices mocked. No database. */
class SearchServiceTests {

	final SearchRepository listings = mock();

	final CalendarService calendar = mock();

	final SearchService service = new SearchService(listings, calendar);

	private static Row row(UUID id, UUID room, String title) {
		return new Row(id, room == null ? PropertyType.HOME : PropertyType.HOTEL, title, null, "Luanda", "Luanda", null,
				null, null, room, room == null ? null : title, 3, 2, null, 0);
	}

	private static SearchRequest request(String q, Long min, Long max, Integer page, Integer size) {
		return new SearchRequest(q, null, null, null, null, min, max, page, size);
	}

	@Test
	void cheapestFirstAndUnpricedLast() {
		UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID(), hidden = UUID.randomUUID();
		when(listings.findLive(any(), any()))
			.thenReturn(List.of(row(a, null, "Sem preço"), row(b, null, "Cara"), row(hidden, null, "Cheia"), row(c, null, "Barata")));
		when(calendar.cheapestOffers(any(), any())).thenReturn(Map.of(a, new Offer(null, 1, null, null), b,
				new Offer(null, 1, 90_000L, null), c, new Offer(null, 1, 30_000L, null)));

		SearchResponse all = service.search(request(null, null, null, null, null));
		assertThat(all.total()).isEqualTo(3);
		assertThat(all.results()).extracting(SearchResponse.Result::title).containsExactly("Barata", "Cara", "Sem preço");

		SearchResponse second = service.search(request(null, null, null, 1, 2));
		assertThat(second.total()).isEqualTo(3);
		assertThat(second.results()).extracting(SearchResponse.Result::title).containsExactly("Sem preço");
	}

	@Test
	void aHotelAppearsOnceWithTheRoomThatWasPriced() {
		UUID hotel = UUID.randomUUID(), doubleRoom = UUID.randomUUID(), suite = UUID.randomUUID();
		when(listings.findLive(any(), any())).thenReturn(List.of(row(hotel, doubleRoom, "Duplo"), row(hotel, suite, "Suite")));
		when(calendar.cheapestOffers(any(), any())).thenReturn(Map.of(hotel, new Offer(suite, 2, 80_000L, 165_000L)));

		var results = service.search(request(null, null, null, null, null)).results();
		assertThat(results).hasSize(1);
		assertThat(results.getFirst().roomName()).isEqualTo("Suite");
		assertThat(results.getFirst().rooms()).isEqualTo(2);
		assertThat(results.getFirst().stayTotal()).isEqualTo(165_000);
	}

	@Test
	void thePlaceIsSplitAtCommas() {
		service.search(request(" Talatona ,, Luanda ", null, null, null, null));
		verify(listings).findLive(List.of("Talatona", "Luanda"), null);
		service.search(request("  ", null, null, null, null));
		verify(listings).findLive(List.of(), null);
	}

	@Test
	void priceRangeMustMakeSense() {
		assertThatThrownBy(() -> service.search(request(null, 50_000L, 20_000L, null, null)))
			.isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getCode()).isEqualTo("search.price.invalid"));
	}

}
