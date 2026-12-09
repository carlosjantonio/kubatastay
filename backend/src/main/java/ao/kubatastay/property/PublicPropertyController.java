package ao.kubatastay.property;

import java.time.Duration;
import java.util.UUID;

import org.springframework.core.io.InputStreamResource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/public")
class PublicPropertyController {

	private final PropertyService service;

	PublicPropertyController(PropertyService service) {
		this.service = service;
	}

	/** Approved listings only; anything else is 404. */
	@GetMapping("/properties/{id}")
	PublicPropertyResponse get(@PathVariable UUID id) {
		return service.getPublic(id);
	}

	@GetMapping("/photos/{photoId}")
	ResponseEntity<InputStreamResource> photo(@PathVariable UUID photoId) {
		PropertyService.StoredPhoto photo = service.openPhoto(photoId);
		// A photo's bytes never change: a new upload gets a new id.
		return ResponseEntity.ok()
			.contentType(MediaType.parseMediaType(photo.contentType()))
			.cacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePublic().immutable())
			.header("X-Content-Type-Options", "nosniff")
			.body(new InputStreamResource(photo.content()));
	}

}
