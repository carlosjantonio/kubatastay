package ao.kubatastay.availability;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface UnitPricingRepository extends JpaRepository<UnitPricing, UUID> {

	List<UnitPricing> findByPropertyId(UUID propertyId);

}
