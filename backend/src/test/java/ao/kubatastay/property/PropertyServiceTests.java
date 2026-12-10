package ao.kubatastay.property;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;

import ao.kubatastay.common.web.ApiException;
import ao.kubatastay.notification.Notices;
import ao.kubatastay.user.UserRepository;

/** Service with mocked repository and storage; no database. */
@ExtendWith(MockitoExtension.class)
class PropertyServiceTests {

	@Mock
	PropertyRepository properties;

	@Mock
	PhotoStorage storage;

	@Mock
	RoomTypeBookings bookings;

	@Mock
	ApplicationEventPublisher events;

	@Mock
	UserRepository users;

	@Mock
	HostVerifications verifications;

	@Mock
	Notices notices;

	PropertyService service;

	final UUID owner = UUID.randomUUID();

	@BeforeEach
	void setUp() {
		service = new PropertyService(properties, storage, bookings, events, users, verifications, notices);
	}

	@Test
	void createSavesADraftForTheOwner() {
		when(properties.save(any())).thenAnswer(inv -> inv.getArgument(0));
		PropertyResponse response = service.create(owner, Fixtures.hotel());
		assertThat(response.ownerId()).isEqualTo(owner);
		assertThat(response.status()).isEqualTo(ListingStatus.DRAFT);
		assertThat(response.missingForReview()).containsExactlyInAnyOrder("photos", "roomTypes");
	}

	@Test
	void someoneElsesListingLooksMissing() {
		UUID id = UUID.randomUUID();
		when(properties.findByIdAndOwnerId(id, owner)).thenReturn(Optional.empty());
		assertThatThrownBy(() -> service.update(owner, id, Fixtures.hotel())).isInstanceOfSatisfying(ApiException.class,
				ex -> {
					assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
					assertThat(ex.getCode()).isEqualTo("property.notFound");
				});
	}

	@Test
	void photoUploadDetectsTypeFromBytesAndStoresUnderTheListing() throws Exception {
		Property p = new Property(owner, Fixtures.hotel());
		when(properties.findByIdAndOwnerId(p.getId(), owner)).thenReturn(Optional.of(p));

		var file = new MockMultipartFile("file", "photo.png", "image/png", Fixtures.JPEG);
		var photo = service.addPhoto(owner, p.getId(), file);

		assertThat(photo.url()).isEqualTo("/api/v1/public/photos/" + photo.id());
		assertThat(p.getPhotos().getFirst().getContentType()).isEqualTo("image/jpeg");
		verify(storage).save(eq(p.getId() + "/" + photo.id() + ".jpg"), eq(Fixtures.JPEG));
	}

	@Test
	void nonImageUploadIsRefusedAndNothingIsStored() throws Exception {
		Property p = new Property(owner, Fixtures.hotel());
		when(properties.findByIdAndOwnerId(p.getId(), owner)).thenReturn(Optional.of(p));

		var file = new MockMultipartFile("file", "photo.jpg", "image/jpeg", "<html>".getBytes());
		assertThatThrownBy(() -> service.addPhoto(owner, p.getId(), file)).isInstanceOfSatisfying(ApiException.class,
				ex -> assertThat(ex.getCode()).isEqualTo("property.photo.type"));
		verify(storage, never()).save(anyString(), any());
		assertThat(p.getPhotos()).isEmpty();
	}

	@Test
	void deletingADraftRemovesItsPhotoFiles() throws Exception {
		Property p = Fixtures.readyHotel(owner);
		when(properties.findByIdAndOwnerId(p.getId(), owner)).thenReturn(Optional.of(p));

		service.delete(owner, p.getId());

		verify(properties).delete(p);
		for (PropertyPhoto photo : p.getPhotos()) {
			verify(storage).delete(photo.getStorageKey());
		}
	}

	@Test
	void roomTypesWithBookingsCannotBeDeletedOrShrunkBelowThem() {
		Property p = Fixtures.readyHotel(owner);
		UUID room = p.getRoomTypes().getFirst().getId();
		when(properties.findByIdAndOwnerId(p.getId(), owner)).thenReturn(Optional.of(p));
		when(bookings.hasBookings(room)).thenReturn(true);
		when(bookings.mostRoomsBooked(p.getId(), room)).thenReturn(3);

		assertThatThrownBy(() -> service.deleteRoomType(owner, p.getId(), room)).isInstanceOfSatisfying(
				ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo("property.roomType.hasBookings"));
		assertThatThrownBy(() -> service.updateRoomType(owner, p.getId(), room, new RoomTypeRequest("Duplo", "", 2, "", 2)))
			.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo("property.roomType.booked"));
		assertThat(service.updateRoomType(owner, p.getId(), room, new RoomTypeRequest("Duplo", "", 2, "", 3)).unitCount())
			.isEqualTo(3);
	}

	@Test
	void approvedListingCannotBeDeleted() {
		Property p = Fixtures.readyHotel(owner);
		p.submitForReview();
		p.approve(UUID.randomUUID());
		when(properties.findByIdAndOwnerId(p.getId(), owner)).thenReturn(Optional.of(p));

		assertThatThrownBy(() -> service.delete(owner, p.getId())).isInstanceOfSatisfying(ApiException.class,
				ex -> assertThat(ex.getCode()).isEqualTo("property.status.notDeletable"));
		verify(properties, never()).delete(any());
	}

	@Test
	void publicViewOnlyShowsApprovedListings() {
		UUID id = UUID.randomUUID();
		when(properties.findByIdAndStatus(id, ListingStatus.APPROVED)).thenReturn(Optional.empty());
		assertThatThrownBy(() -> service.getPublic(id)).isInstanceOfSatisfying(ApiException.class,
				ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
	}

	@Test
	void adminApprovesAndRecordsWho() {
		Property p = Fixtures.readyHotel(owner);
		p.submitForReview();
		when(properties.findById(p.getId())).thenReturn(Optional.of(p));
		assertThatThrownBy(() -> service.approve(UUID.randomUUID(), p.getId())).isInstanceOfSatisfying(ApiException.class,
				ex -> assertThat(ex.getCode()).isEqualTo("property.owner.unverified"));

		when(verifications.isVerified(owner)).thenReturn(true);
		assertThat(service.approve(UUID.randomUUID(), p.getId()).status()).isEqualTo(ListingStatus.APPROVED);
		verify(notices).send(owner, "listing.approved", "/listings/" + p.getId(), p.getTitle());
	}

	@Test
	void onlyLiveListingsArePausedAndOnlyPausedOnesResumed() {
		Property p = Fixtures.readyHotel(owner);
		when(properties.findAndLock(p.getId())).thenReturn(Optional.of(p));
		assertThatThrownBy(() -> service.pause(UUID.randomUUID(), p.getId(), "x")).isInstanceOfSatisfying(ApiException.class,
				ex -> assertThat(ex.getCode()).isEqualTo("property.status.notLive"));
		p.submitForReview();
		p.approve(UUID.randomUUID());
		assertThatThrownBy(() -> service.resume(p.getId())).isInstanceOfSatisfying(ApiException.class,
				ex -> assertThat(ex.getCode()).isEqualTo("property.status.notPaused"));

		PropertyResponse paused = service.pause(UUID.randomUUID(), p.getId(), " Queixa de um hóspede ");
		assertThat(paused.status()).isEqualTo(ListingStatus.PAUSED);
		assertThat(paused.pauseReason()).isEqualTo("Queixa de um hóspede");
		assertThat(p.isDeletable()).isFalse();
		assertThat(service.resume(p.getId()).pauseReason()).isNull();
	}

}
