package ao.kubatastay.search;

import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Search for live listings. No login needed. */
@RestController
@RequestMapping("/api/v1/public/search")
class SearchController {

	private final SearchService service;

	SearchController(SearchService service) {
		this.service = service;
	}

	@GetMapping
	SearchResponse search(@Validated @ModelAttribute SearchRequest request) {
		return service.search(request);
	}

}
