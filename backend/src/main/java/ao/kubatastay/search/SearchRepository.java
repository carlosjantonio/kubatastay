package ao.kubatastay.search;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import ao.kubatastay.property.PropertyType;

/** Live listings in a place, one row for each unit: a room type, or a whole home. */
@Repository
class SearchRepository {

	private final JdbcClient jdbc;

	SearchRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	record Row(UUID propertyId, PropertyType type, String title, String neighbourhood, String city, String province,
			BigDecimal approxLatitude, BigDecimal approxLongitude, UUID photoId, UUID roomTypeId, String roomName,
			int unitCount, Integer capacity, BigDecimal rating, int reviewCount) {
	}

	/**
	 * Every place part must appear in the neighbourhood, city or province,
	 * ignoring case and accents. Coordinates are rounded to about 1 km, as on the
	 * listing page. Newest listings first.
	 */
	List<Row> findLive(List<String> placeParts, StayType type) {
		return jdbc.sql("""
				SELECT p.id AS property_id, p.type, p.title, p.neighbourhood, p.city, p.province,
				       round(p.latitude, 2) AS approx_latitude, round(p.longitude, 2) AS approx_longitude,
				       (SELECT ph.id FROM property_photos ph WHERE ph.property_id = p.id
				        ORDER BY ph.position LIMIT 1) AS photo_id,
				       r.id AS room_type_id, r.name AS room_name,
				       coalesce(r.unit_count, 1) AS unit_count, coalesce(r.capacity, p.max_guests) AS capacity,
				       reviewed.rating, reviewed.review_count
				FROM properties p
				CROSS JOIN LATERAL (
				    SELECT round(avg(v.rating), 1) AS rating, count(*) AS review_count
				    FROM visible_reviews v WHERE v.property_id = p.id AND v.author = 'GUEST') reviewed
				LEFT JOIN room_types r ON r.property_id = p.id AND p.type <> 'HOME'
				WHERE p.status = 'APPROVED'
				  AND (p.type = 'HOME' OR r.id IS NOT NULL)
				  AND (CAST(:type AS text) IS NULL OR (p.type = 'HOME') = (:type = 'HOME'))
				  AND NOT EXISTS (
				      SELECT 1 FROM unnest(CAST(:parts AS text[])) AS part
				      WHERE strpos(lower(unaccent(concat_ws(', ', p.neighbourhood, p.city, p.province))),
				                   lower(unaccent(part))) = 0)
				ORDER BY p.created_at DESC, p.id, r.created_at
				""")
			.param("type", type == null ? null : type.name())
			.param("parts", placeParts.toArray(String[]::new))
			.query(Row.class)
			.list();
	}

}
