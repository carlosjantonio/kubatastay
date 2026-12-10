package ao.kubatastay.property;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface PropertyRepository extends JpaRepository<Property, UUID> {

	List<Property> findByOwnerIdOrderByCreatedAtDesc(UUID ownerId);

	List<Property> findByStatusOrderBySubmittedAtAsc(ListingStatus status);

	Optional<Property> findByIdAndOwnerId(UUID id, UUID ownerId);

	/** Makes everything that counts this listing's free rooms wait its turn. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select p from Property p where p.id = :id")
	Optional<Property> findAndLock(UUID id);

	Optional<Property> findByIdAndStatus(UUID id, ListingStatus status);

	@Query("select p from PropertyPhoto p join fetch p.property where p.id = :photoId")
	Optional<PropertyPhoto> findPhoto(UUID photoId);

}
