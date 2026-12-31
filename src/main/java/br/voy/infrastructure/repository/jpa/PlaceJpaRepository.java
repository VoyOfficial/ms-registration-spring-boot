package br.voy.infrastructure.repository.jpa;

import br.voy.infrastructure.model.PlaceModel;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PlaceJpaRepository extends JpaRepository<PlaceModel, Long> {

    Optional<PlaceModel> findById(Long placeId);

    List<PlaceModel> findByCity(String city);

    Optional<PlaceModel> findByGooglePlaceId(String googlePlaceId);

    List<PlaceModel> findByGooglePlaceIdIn(Collection<String> googlePlaceIds);

    @Query(
            "SELECT p FROM PlaceModel p WHERE p.latitude BETWEEN :minLat AND :maxLat AND p.longitude BETWEEN :minLon AND :maxLon AND (p.visibility IS NULL OR p.visibility = 'PUBLISHED') AND p.mergedIntoId IS NULL AND (p.permanentlyClosed IS NULL OR p.permanentlyClosed = false)")
    List<PlaceModel> findByBoundingBox(
            @Param("minLat") double minLat,
            @Param("maxLat") double maxLat,
            @Param("minLon") double minLon,
            @Param("maxLon") double maxLon);

    @Query(
            "SELECT p FROM PlaceModel p WHERE p.latitude BETWEEN :minLat AND :maxLat AND p.longitude BETWEEN :minLon AND :maxLon AND (p.visibility IS NULL OR p.visibility = 'PUBLISHED') AND p.mergedIntoId IS NULL AND (p.permanentlyClosed IS NULL OR p.permanentlyClosed = false) AND p.status = true AND p.endRecommendation IS NOT NULL AND p.endRecommendation >= :today AND (p.startRecommendation IS NULL OR p.startRecommendation <= :today)")
    List<PlaceModel> findActiveRecommendedByBoundingBox(
            @Param("minLat") double minLat,
            @Param("maxLat") double maxLat,
            @Param("minLon") double minLon,
            @Param("maxLon") double maxLon,
            @Param("today") LocalDate today);

    @Query(
            value =
                    "SELECT * FROM registration.place p "
                            + "WHERE NOT (p.latitude = 0 AND p.longitude = 0) "
                            + "AND (6371000 * acos(cos(radians(:latitude)) * cos(radians(p.latitude)) * "
                            + "cos(radians(p.longitude) - radians(:longitude)) + sin(radians(:latitude)) * "
                            + "sin(radians(p.latitude)))) <= :radiusInMeters "
                            + "AND (p.visibility IS NULL OR p.visibility = 'PUBLISHED') "
                            + "AND p.merged_into_id IS NULL "
                            + "AND (p.permanently_closed IS NULL OR p.permanently_closed = FALSE) "
                            + "ORDER BY (6371000 * acos(cos(radians(:latitude)) * cos(radians(p.latitude)) * "
                            + "cos(radians(p.longitude) - radians(:longitude)) + sin(radians(:latitude)) * "
                            + "sin(radians(p.latitude)))), p.id",
            nativeQuery = true)
    List<PlaceModel> findNearbyPlacesByCoordinates(
            @Param("latitude") double latitude,
            @Param("longitude") double longitude,
            @Param("radiusInMeters") int radiusInMeters);

    @Query(
            "SELECT p FROM PlaceModel p WHERE (p.latitude = 0 OR p.latitude IS NULL) AND (p.longitude = 0 OR p.longitude IS NULL) AND p.mergedIntoId IS NULL AND (p.visibility IS NULL OR p.visibility = 'PUBLISHED')")
    List<PlaceModel> findPlacesWithMissingCoordinates();

    List<PlaceModel> findByNameContainingIgnoreCase(String name);

    @Query(
            "SELECT p FROM PlaceModel p WHERE p.localScore > :minScore AND p.local = true AND (p.permanentlyClosed IS NULL OR p.permanentlyClosed = false) AND (p.visibility IS NULL OR p.visibility = 'PUBLISHED') AND p.mergedIntoId IS NULL")
    List<PlaceModel> findByLocalScoreGreaterThan(@Param("minScore") BigDecimal minScore);

    @Query(
            value =
                    "SELECT * FROM registration.place p "
                            + "WHERE p.local_score > :minScore "
                            + "AND p.is_local = true "
                            + "AND (p.permanently_closed IS NULL OR p.permanently_closed = false) "
                            + "AND (p.visibility IS NULL OR p.visibility = 'PUBLISHED') "
                            + "AND p.merged_into_id IS NULL "
                            + "AND p.latitude != 0 AND p.longitude != 0 "
                            + "AND (6371000 * acos(cos(radians(:latitude)) * cos(radians(p.latitude)) * "
                            + "cos(radians(p.longitude) - radians(:longitude)) + sin(radians(:latitude)) * "
                            + "sin(radians(p.latitude)))) <= :radiusInMeters",
            nativeQuery = true)
    List<PlaceModel> findByLocalScoreGreaterThanNear(
            @Param("minScore") BigDecimal minScore,
            @Param("latitude") double latitude,
            @Param("longitude") double longitude,
            @Param("radiusInMeters") int radiusInMeters);

    @Query(
            "SELECT p FROM PlaceModel p WHERE p.mergedIntoId IS NULL AND (p.visibility IS NULL OR p.visibility <> 'PENDING_REVIEW')")
    List<PlaceModel> findResolvable();

    @Query(
            "SELECT p FROM PlaceModel p WHERE p.mergedIntoId IS NULL AND (p.visibility IS NULL OR p.visibility <> 'PENDING_REVIEW') AND p.destinationId = :destinationId")
    List<PlaceModel> findResolvableByDestinationId(@Param("destinationId") Long destinationId);

    @Query(
            "SELECT p FROM PlaceModel p WHERE p.mergedIntoId IS NULL AND (p.visibility IS NULL OR p.visibility <> 'PENDING_REVIEW') AND p.destinationId IS NULL")
    List<PlaceModel> findResolvableMissingDestination();

    @Query(
            "SELECT p FROM PlaceModel p WHERE p.mergedIntoId IS NULL AND (p.visibility IS NULL OR p.visibility <> 'PENDING_REVIEW') AND p.latitude BETWEEN :minLat AND :maxLat AND p.longitude BETWEEN :minLon AND :maxLon")
    List<PlaceModel> findResolvableNear(
            @Param("minLat") double minLat,
            @Param("maxLat") double maxLat,
            @Param("minLon") double minLon,
            @Param("maxLon") double maxLon);

    @Query(
            "SELECT p FROM PlaceModel p WHERE p.googlePlaceId IS NOT NULL AND (p.googleExpiresAt IS NULL OR p.googleExpiresAt < :now) AND p.mergedIntoId IS NULL AND (p.visibility IS NULL OR p.visibility = 'PUBLISHED')")
    List<PlaceModel> findExpiredGoogle(@Param("now") LocalDateTime now);

    @Query(
            "SELECT p FROM PlaceModel p WHERE p.mergedIntoId IS NULL AND (p.visibility IS NULL OR p.visibility = 'PUBLISHED') AND (p.origin IS NULL OR p.origin <> 'GOOGLE') AND p.latitude BETWEEN :minLat AND :maxLat AND p.longitude BETWEEN :minLon AND :maxLon")
    List<PlaceModel> findOwnBaseCandidates(
            @Param("minLat") double minLat,
            @Param("maxLat") double maxLat,
            @Param("minLon") double minLon,
            @Param("maxLon") double maxLon);

    @Query("SELECT p FROM PlaceModel p WHERE p.destinationId IS NULL")
    List<PlaceModel> findMissingDestination();
}
