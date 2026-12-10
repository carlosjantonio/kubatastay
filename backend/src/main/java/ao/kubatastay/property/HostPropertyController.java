package ao.kubatastay.property;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import ao.kubatastay.property.PropertyResponse.PhotoResponse;
import ao.kubatastay.property.PropertyResponse.RoomTypeResponse;

/** An owner's own listings. Hosts and property managers only (see SecurityConfig). */
@RestController
@RequestMapping("/api/v1/host/properties")
class HostPropertyController {

	private final PropertyService service;

	HostPropertyController(PropertyService service) {
		this.service = service;
	}

	private static UUID owner(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	PropertyResponse create(@AuthenticationPrincipal Jwt jwt, @Validated @RequestBody PropertyRequest request) {
		return service.create(owner(jwt), request);
	}

	@GetMapping
	List<PropertyResponse> list(@AuthenticationPrincipal Jwt jwt) {
		return service.listMine(owner(jwt));
	}

	@GetMapping("/{id}")
	PropertyResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
		return service.getMine(owner(jwt), id);
	}

	@PutMapping("/{id}")
	PropertyResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
			@Validated @RequestBody PropertyRequest request) {
		return service.update(owner(jwt), id, request);
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
		service.delete(owner(jwt), id);
	}

	@PostMapping("/{id}/submit")
	PropertyResponse submit(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
		return service.submitForReview(owner(jwt), id);
	}

	@PostMapping("/{id}/room-types")
	@ResponseStatus(HttpStatus.CREATED)
	RoomTypeResponse addRoomType(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
			@Validated @RequestBody RoomTypeRequest request) {
		return service.addRoomType(owner(jwt), id, request);
	}

	@PutMapping("/{id}/room-types/{roomTypeId}")
	RoomTypeResponse updateRoomType(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
			@PathVariable UUID roomTypeId, @Validated @RequestBody RoomTypeRequest request) {
		return service.updateRoomType(owner(jwt), id, roomTypeId, request);
	}

	@DeleteMapping("/{id}/room-types/{roomTypeId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void deleteRoomType(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @PathVariable UUID roomTypeId) {
		service.deleteRoomType(owner(jwt), id, roomTypeId);
	}

	@PostMapping("/{id}/photos")
	@ResponseStatus(HttpStatus.CREATED)
	PhotoResponse addPhoto(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
			@RequestParam("file") MultipartFile file) {
		return service.addPhoto(owner(jwt), id, file);
	}

	@DeleteMapping("/{id}/photos/{photoId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void deletePhoto(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @PathVariable UUID photoId) {
		service.deletePhoto(owner(jwt), id, photoId);
	}

	@PutMapping("/{id}/photos/order")
	PropertyResponse reorderPhotos(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
			@RequestBody List<UUID> photoIds) {
		return service.reorderPhotos(owner(jwt), id, photoIds);
	}

}
