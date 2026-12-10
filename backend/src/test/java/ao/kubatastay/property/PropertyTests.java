package ao.kubatastay.property;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import ao.kubatastay.common.web.ApiException;

/** Listing rules, no database. */
class PropertyTests {

	private final UUID owner = UUID.randomUUID();

	private final UUID admin = UUID.randomUUID();

	@Test
	void newListingIsADraftWithTrimmedFields() {
		Property p = new Property(owner, Fixtures.hotel());
		assertThat(p.getStatus()).isEqualTo(ListingStatus.DRAFT);
		assertThat(p.getOwnerId()).isEqualTo(owner);
		assertThat(p.getAmenities()).containsExactlyInAnyOrder(Amenity.WIFI, Amenity.GENERATOR);
	}

	@Test
	void whatsappNumberIsOptionalAndKeepsItsCountryCode() {
		Property p = new Property(owner, Fixtures.hotel());
		assertThat(p.getWhatsapp()).isEqualTo("+244923456789");
		assertThat(PublicPropertyResponse.from(p).whatsapp()).isEqualTo("+244923456789");
		p.update(withWhatsapp("  "));
		assertThat(p.getWhatsapp()).isNull();
		p.update(withWhatsapp("+351 912 345 678"));
		assertThat(p.getWhatsapp()).isEqualTo("+351912345678");
		assertThatThrownBy(() -> p.update(withWhatsapp("12345"))).isInstanceOfSatisfying(ApiException.class,
				ex -> assertThat(ex.getCode()).isEqualTo("property.whatsapp.invalid"));
	}

	private static PropertyRequest withWhatsapp(String number) {
		PropertyRequest r = Fixtures.hotel();
		return new PropertyRequest(r.type(), r.title(), r.description(), r.houseRules(), r.province(), r.city(),
				r.neighbourhood(), r.address(), r.latitude(), r.longitude(), r.checkInFrom(), r.checkOutUntil(),
				r.cancellationPolicy(), r.maxGuests(), r.bedrooms(), r.bathrooms(), r.amenities(), number);
	}

	@Test
	void hotelIgnoresHomeOnlyFields() {
		Property p = new Property(owner, Fixtures.request(PropertyType.HOTEL, 6));
		assertThat(p.getMaxGuests()).isNull();
		assertThat(p.getBedrooms()).isNull();
	}

	@Test
	void emptyHotelListsEverythingItLacks() {
		Property p = new Property(owner, Fixtures.hotel());
		assertThat(p.missingForReview()).containsExactlyInAnyOrder("photos", "roomTypes");
	}

	@Test
	void homeNeedsMaxGuestsNotRoomTypes() {
		Property p = new Property(owner, Fixtures.home(null));
		assertThat(p.missingForReview()).contains("maxGuests").doesNotContain("roomTypes");
	}

	@Test
	void homeCannotHaveRoomTypes() {
		Property p = new Property(owner, Fixtures.home(4));
		assertThatThrownBy(() -> p.addRoomType(Fixtures.doubleRoom())).isInstanceOfSatisfying(ApiException.class,
				ex -> assertThat(ex.getCode()).isEqualTo("property.roomTypes.notAllowed"));
	}

	@Test
	void typeCannotChange() {
		Property p = new Property(owner, Fixtures.hotel());
		assertThatThrownBy(() -> p.update(Fixtures.home(4))).isInstanceOfSatisfying(ApiException.class,
				ex -> assertThat(ex.getCode()).isEqualTo("property.type.immutable"));
	}

	@Test
	void incompleteListingCannotBeSubmittedAndSaysWhy() {
		Property p = new Property(owner, Fixtures.hotel());
		assertThatThrownBy(p::submitForReview).isInstanceOfSatisfying(ApiException.class, ex -> {
			assertThat(ex.getCode()).isEqualTo("property.incomplete");
			assertThat(ex.getDetails().get("missing")).isEqualTo(List.of("photos", "roomTypes"));
		});
		assertThat(p.getStatus()).isEqualTo(ListingStatus.DRAFT);
	}

	@Test
	void reviewFlowDraftPendingApproved() {
		Property p = Fixtures.readyHotel(owner);
		p.submitForReview();
		assertThat(p.getStatus()).isEqualTo(ListingStatus.PENDING_REVIEW);
		assertThat(p.getSubmittedAt()).isNotNull();

		p.approve(admin);
		assertThat(p.getStatus()).isEqualTo(ListingStatus.APPROVED);
		assertThat(p.isDeletable()).isFalse();
	}

	@Test
	void rejectedListingCanBeFixedAndResubmitted() {
		Property p = Fixtures.readyHotel(owner);
		p.submitForReview();
		p.reject(admin, "  Fotos escuras ");
		assertThat(p.getStatus()).isEqualTo(ListingStatus.REJECTED);
		assertThat(p.getRejectionReason()).isEqualTo("Fotos escuras");

		p.submitForReview();
		assertThat(p.getStatus()).isEqualTo(ListingStatus.PENDING_REVIEW);
		assertThat(p.getRejectionReason()).isNull();
	}

	@Test
	void onlyPendingListingsCanBeReviewed() {
		Property p = Fixtures.readyHotel(owner);
		assertThatThrownBy(() -> p.approve(admin)).isInstanceOfSatisfying(ApiException.class,
				ex -> assertThat(ex.getCode()).isEqualTo("property.status.notPending"));
	}

	@Test
	void approvedListingCannotBeSubmittedAgain() {
		Property p = Fixtures.readyHotel(owner);
		p.submitForReview();
		p.approve(admin);
		assertThatThrownBy(p::submitForReview).isInstanceOfSatisfying(ApiException.class,
				ex -> assertThat(ex.getCode()).isEqualTo("property.status.notSubmittable"));
	}

	@Test
	void photoLimitIsEnforced() {
		Property p = new Property(owner, Fixtures.hotel());
		for (int i = 0; i < Property.MAX_PHOTOS; i++) {
			p.addPhoto(UUID.randomUUID(), "k" + i, "image/jpeg", 1);
		}
		assertThatThrownBy(() -> p.addPhoto(UUID.randomUUID(), "x", "image/jpeg", 1))
			.isInstanceOfSatisfying(ApiException.class,
					ex -> assertThat(ex.getCode()).isEqualTo("property.photos.tooMany"));
	}

	@Test
	void photosCanBeReordered() {
		Property p = Fixtures.readyHotel(owner);
		List<UUID> ids = p.getPhotos().stream().map(PropertyPhoto::getId).toList();
		List<UUID> reversed = ids.reversed();

		p.reorderPhotos(reversed);

		assertThat(p.getPhotos().stream().map(PropertyPhoto::getId).toList()).isEqualTo(reversed);
		assertThatThrownBy(() -> p.reorderPhotos(List.of(ids.getFirst()))).isInstanceOf(ApiException.class);
	}

	@Test
	void publicViewRoundsTheLocationAndHidesTheAddress() {
		PublicPropertyResponse view = PublicPropertyResponse.from(Fixtures.readyHotel(owner));
		assertThat(view.approxLatitude()).hasToString("-8.81");
		assertThat(view.approxLongitude()).hasToString("13.23");
		assertThat(PublicPropertyResponse.class.getRecordComponents())
			.extracting(c -> c.getName())
			.doesNotContain("address", "ownerId", "latitude", "longitude");
	}

}
