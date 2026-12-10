package ao.kubatastay.property;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface PropertyRepository extends JpaRepository<Property, UUID> {

	List<Property> findByOwnerIdOrderByCreatedAtDesc(UUID ownerId);

	List<Property> findByStatusOrderBySubmittedAtAsc(ListingStatus status);

	Optional<Property> findByIdAndOwnerId(UUID id, UUID ownerId);

	Optional<Property> findByIdAndStatus(UUID id, ListingStatus status);

	@Query("select p from PropertyPhoto p join fetch p.property where p.id = :photoId")
	Optional<PropertyPhoto> findPhoto(UUID photoId);

}
