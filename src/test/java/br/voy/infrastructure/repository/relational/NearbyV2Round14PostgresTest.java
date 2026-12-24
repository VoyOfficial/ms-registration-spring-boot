package br.voy.infrastructure.repository.relational;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.domain.entity.OpenPlaceRecord;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceOrigin;
import br.voy.domain.entity.PlaceSource;
import br.voy.domain.exception.PlacePersistenceConflictException;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.service.OpenDataIngestionService;
import br.voy.domain.service.PlacePersistService;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
class NearbyV2Round14PostgresTest {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @Autowired private PlacePersistService placePersistService;
    @Autowired private PlaceRepository placeRepository;
    @Autowired private OpenDataIngestionService openDataIngestionService;
    @Autowired private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("Upsert follows a published survivor when the Google id sits on the absorbed row")
    void upsertFollowsPublishedSurvivorHoldingGoogleId() {
        Long survivor =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place (name, address, latitude, longitude, origin, visibility) "
                                + "VALUES ('Survivor Cafe', 'Rua', -29.371, -50.871, 'OSM', 'PUBLISHED') RETURNING id",
                        Long.class);
        jdbcTemplate.update(
                "INSERT INTO registration.place (name, address, latitude, longitude, origin, visibility, google_place_id, merged_into_id) "
                        + "VALUES ('Absorbed Cafe', 'Rua', -29.371, -50.871, 'GOOGLE', 'PUBLISHED', 'ChIJ-round14-survivor', ?)",
                survivor);

        Place saved =
                placePersistService.upsertPreservingOrigin(
                        Place.builder()
                                .name("Survivor Cafe")
                                .googlePlaceId("ChIJ-round14-survivor")
                                .latitude(-29.371)
                                .longitude(-50.871)
                                .rating(4.5f)
                                .origin(PlaceOrigin.GOOGLE)
                                .build());

        assertEquals(survivor, saved.getId());
        assertEquals(
                "ChIJ-round14-survivor",
                jdbcTemplate.queryForObject(
                        "SELECT google_place_id FROM registration.place WHERE id = ?",
                        String.class,
                        survivor));
        assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE google_place_id = 'ChIJ-round14-survivor'",
                        Integer.class));
        assertEquals(
                4.5f,
                jdbcTemplate.queryForObject(
                        "SELECT rating FROM registration.place WHERE id = ?",
                        Float.class,
                        survivor));
    }

    @Test
    @DisplayName("Upsert rejects a Google id held by an absorbed row whose survivor is unpublished")
    void upsertRejectsMergedHolderWithUnpublishedSurvivor() {
        Long hiddenSurvivor =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place (name, address, latitude, longitude, origin, visibility) "
                                + "VALUES ('Hidden Survivor', 'Rua', -29.372, -50.872, 'OSM', 'PENDING_REVIEW') RETURNING id",
                        Long.class);
        jdbcTemplate.update(
                "INSERT INTO registration.place (name, address, latitude, longitude, origin, visibility, google_place_id, merged_into_id) "
                        + "VALUES ('Absorbed Hidden', 'Rua', -29.372, -50.872, 'GOOGLE', 'PUBLISHED', 'ChIJ-round14-hidden', ?)",
                hiddenSurvivor);
        int before =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place", Integer.class);

        assertThrows(
                PlacePersistenceConflictException.class,
                () ->
                        placePersistService.upsertPreservingOrigin(
                                Place.builder()
                                        .name("Hidden Survivor")
                                        .googlePlaceId("ChIJ-round14-hidden")
                                        .latitude(-29.372)
                                        .longitude(-50.872)
                                        .origin(PlaceOrigin.GOOGLE)
                                        .build()));

        assertEquals(
                before,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place", Integer.class));
        assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE google_place_id = 'ChIJ-round14-hidden'",
                        Integer.class));
        assertEquals(
                hiddenSurvivor,
                jdbcTemplate.queryForObject(
                        "SELECT merged_into_id FROM registration.place WHERE google_place_id = 'ChIJ-round14-hidden'",
                        Long.class));
    }

    @Test
    @DisplayName("Expired Google lookup skips absorbed and unpublished rows")
    void expiredGoogleLookupSkipsMergedAndUnpublished() {
        jdbcTemplate.update(
                "INSERT INTO registration.place (name, address, latitude, longitude, origin, visibility, google_place_id, google_expires_at) "
                        + "VALUES ('Expired Published', 'Rua', -29.373, -50.873, 'GOOGLE', 'PUBLISHED', 'ChIJ-round14-expired-ok', NOW() - INTERVAL '2 days')");
        Long published =
                jdbcTemplate.queryForObject(
                        "SELECT id FROM registration.place WHERE google_place_id = 'ChIJ-round14-expired-ok'",
                        Long.class);
        jdbcTemplate.update(
                "INSERT INTO registration.place (name, address, latitude, longitude, origin, visibility, google_place_id, google_expires_at, merged_into_id) "
                        + "VALUES ('Expired Merged', 'Rua', -29.373, -50.873, 'GOOGLE', 'PUBLISHED', 'ChIJ-round14-expired-merged', NOW() - INTERVAL '2 days', ?)",
                published);
        jdbcTemplate.update(
                "INSERT INTO registration.place (name, address, latitude, longitude, origin, visibility, google_place_id, google_expires_at) "
                        + "VALUES ('Expired Hidden', 'Rua', -29.373, -50.873, 'GOOGLE', 'PENDING_REVIEW', 'ChIJ-round14-expired-hidden', NOW() - INTERVAL '2 days')");

        List<Place> expired = placeRepository.findExpiredGooglePlaces(LocalDateTime.now());
        List<String> ids =
                expired.stream()
                        .map(Place::getGooglePlaceId)
                        .filter(id -> id != null && id.startsWith("ChIJ-round14-expired-"))
                        .toList();

        assertTrue(ids.contains("ChIJ-round14-expired-ok"));
        assertFalse(ids.contains("ChIJ-round14-expired-merged"));
        assertFalse(ids.contains("ChIJ-round14-expired-hidden"));
    }

    @Test
    @DisplayName("Own-base matcher query keeps only published unmerged non-Google rows inside 50 m")
    void ownBaseCandidatesStayInsidePublishedBox() {
        jdbcTemplate.update(
                "INSERT INTO registration.place (name, address, latitude, longitude, origin, visibility) "
                        + "VALUES ('Bound Cafe', 'Rua', -29.374, -50.874, 'OSM', 'PUBLISHED')");
        jdbcTemplate.update(
                "INSERT INTO registration.place (name, address, latitude, longitude, origin, visibility) "
                        + "VALUES ('Bound Cafe', 'Rua', -29.390, -50.890, 'OSM', 'PUBLISHED')");
        jdbcTemplate.update(
                "INSERT INTO registration.place (name, address, latitude, longitude, origin, visibility) "
                        + "VALUES ('Bound Cafe', 'Rua', -29.374, -50.874, 'OSM', 'PENDING_REVIEW')");
        jdbcTemplate.update(
                "INSERT INTO registration.place (name, address, latitude, longitude, origin, visibility) "
                        + "VALUES ('Bound Cafe', 'Rua', -29.374, -50.874, 'GOOGLE', 'PUBLISHED')");
        Long survivor =
                jdbcTemplate.queryForObject(
                        "SELECT id FROM registration.place WHERE name = 'Bound Cafe' AND origin = 'OSM' AND visibility = 'PUBLISHED' AND latitude = -29.374",
                        Long.class);
        jdbcTemplate.update(
                "INSERT INTO registration.place (name, address, latitude, longitude, origin, visibility, merged_into_id) "
                        + "VALUES ('Bound Cafe', 'Rua', -29.374, -50.874, 'OSM', 'PUBLISHED', ?)",
                survivor);

        List<Place> candidates = placeRepository.findOwnBaseCandidates(-29.374, -50.874, 50);

        assertEquals(1, candidates.size());
        assertEquals(survivor, candidates.get(0).getId());
        assertEquals(PlaceOrigin.OSM, candidates.get(0).getOrigin());
    }

    @Test
    @DisplayName("Reingest of a merged source link updates the published survivor")
    void reingestFollowsPublishedSurvivor() {
        Long survivor =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place (name, address, latitude, longitude, origin, visibility, category) "
                                + "VALUES ('Old Survivor Name', 'Rua', -29.375, -50.875, 'OSM', 'PUBLISHED', 'cafe') RETURNING id",
                        Long.class);
        Long absorbed =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place (name, address, latitude, longitude, origin, visibility, category, merged_into_id) "
                                + "VALUES ('Absorbed Link Cafe', 'Rua', -29.375, -50.875, 'FSQ_OS', 'PUBLISHED', 'cafe', ?) RETURNING id",
                        Long.class,
                        survivor);
        jdbcTemplate.update(
                "INSERT INTO registration.place_source_link (place_id, source, external_id, linked_at) "
                        + "VALUES (?, 'FSQ_OS', 'fsq-round14-reingest', CURRENT_TIMESTAMP)",
                absorbed);

        int created =
                openDataIngestionService.ingest(
                        List.of(
                                OpenPlaceRecord.builder()
                                        .externalId("fsq-round14-reingest")
                                        .name("New Survivor Name")
                                        .address("Rua Nova")
                                        .latitude(-29.375)
                                        .longitude(-50.875)
                                        .category("cafe")
                                        .source(PlaceSource.FSQ_OS)
                                        .build()),
                        null,
                        0d);

        assertEquals(0, created);
        assertEquals(
                "New Survivor Name",
                jdbcTemplate.queryForObject(
                        "SELECT name FROM registration.place WHERE id = ?",
                        String.class,
                        survivor));
        assertEquals(
                "Absorbed Link Cafe",
                jdbcTemplate.queryForObject(
                        "SELECT name FROM registration.place WHERE id = ?",
                        String.class,
                        absorbed));
    }

    @Test
    @DisplayName("Own-base candidate query returns case and accent variants inside 50 m")
    void ownBaseCandidatesIncludeCaseAndAccentVariants() {
        jdbcTemplate.update(
                "INSERT INTO registration.place (name, address, latitude, longitude, origin, visibility) "
                        + "VALUES ('Café Colonial', 'Rua', -29.376, -50.876, 'OSM', 'PUBLISHED')");
        assertTrue(
                placeRepository.findOwnBaseCandidates(-29.376, -50.876, 50).stream()
                        .anyMatch(place -> "Café Colonial".equals(place.getName())));
        assertEquals(
                "Café Colonial",
                placePersistService
                        .findExisting(
                                Place.builder()
                                        .name("cafe colonial")
                                        .googlePlaceId("ChIJ-accent")
                                        .latitude(-29.376)
                                        .longitude(-50.876)
                                        .build())
                        .orElseThrow()
                        .getName());
    }

    @Test
    @DisplayName("Missing-coordinate lookup skips merged and pending-review rows")
    void missingCoordinatesSkipHiddenRows() {
        jdbcTemplate.update(
                "INSERT INTO registration.place (name, address, latitude, longitude, origin, visibility) "
                        + "VALUES ('Missing Published', 'Rua', 0, 0, 'OSM', 'PUBLISHED')");
        jdbcTemplate.update(
                "INSERT INTO registration.place (name, address, latitude, longitude, origin, visibility) "
                        + "VALUES ('Missing Hidden', 'Rua', 0, 0, 'OSM', 'PENDING_REVIEW')");
        Long survivor =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place (name, address, latitude, longitude, origin, visibility) "
                                + "VALUES ('Missing Survivor', 'Rua', -29.37, -50.87, 'OSM', 'PUBLISHED') RETURNING id",
                        Long.class);
        jdbcTemplate.update(
                "INSERT INTO registration.place (name, address, latitude, longitude, origin, visibility, merged_into_id) "
                        + "VALUES ('Missing Merged', 'Rua', 0, 0, 'GOOGLE', 'PUBLISHED', ?)",
                survivor);
        var names =
                placeRepository.findPlacesWithMissingCoordinates().stream()
                        .map(Place::getName)
                        .toList();
        assertTrue(names.contains("Missing Published"));
        assertFalse(names.contains("Missing Hidden"));
        assertFalse(names.contains("Missing Merged"));
    }

    @Test
    @DisplayName(
            "Upsert conflicts when a Google id is held by an absorbed row and a published twin exists")
    void upsertConflictsBeforeMatchingPublishedTwin() {
        Long hiddenSurvivor =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place (name, address, latitude, longitude, origin, visibility) "
                                + "VALUES ('Hidden Twin Survivor', 'Rua', -29.373, -50.873, 'OSM', 'PENDING_REVIEW') RETURNING id",
                        Long.class);
        jdbcTemplate.update(
                "INSERT INTO registration.place (name, address, latitude, longitude, origin, visibility, google_place_id, merged_into_id) "
                        + "VALUES ('Absorbed Twin Holder', 'Rua', -29.373, -50.873, 'GOOGLE', 'PUBLISHED', 'ChIJ-round15-twin', ?)",
                hiddenSurvivor);
        jdbcTemplate.update(
                "INSERT INTO registration.place (name, address, latitude, longitude, origin, visibility) "
                        + "VALUES ('Published Twin Cafe', 'Rua', -29.373, -50.873, 'OSM', 'PUBLISHED')");

        assertThrows(
                PlacePersistenceConflictException.class,
                () ->
                        placePersistService.upsertPreservingOrigin(
                                Place.builder()
                                        .name("Published Twin Cafe")
                                        .googlePlaceId("ChIJ-round15-twin")
                                        .latitude(-29.373)
                                        .longitude(-50.873)
                                        .origin(PlaceOrigin.GOOGLE)
                                        .build()));
        assertEquals(
                0,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE name = 'Published Twin Cafe' AND google_place_id = 'ChIJ-round15-twin'",
                        Integer.class));
    }

    @Test
    @DisplayName("Nearby lookup keeps a zero latitude when longitude is not zero")
    void nearbyKeepsZeroLatitudeWithNonZeroLongitude() {
        jdbcTemplate.update(
                "INSERT INTO registration.place (name, address, latitude, longitude, origin, visibility) "
                        + "VALUES ('Equator Cafe', 'Rua', 0, -50.875, 'OSM', 'PUBLISHED')");
        jdbcTemplate.update(
                "INSERT INTO registration.place (name, address, latitude, longitude, origin, visibility) "
                        + "VALUES ('Null Island', 'Rua', 0, 0, 'OSM', 'PUBLISHED')");
        var names =
                placeRepository.findNearbyPlacesByCoordinates(0d, -50.875d, 800).stream()
                        .map(Place::getName)
                        .toList();
        assertTrue(names.contains("Equator Cafe"));
        assertFalse(names.contains("Null Island"));
    }
}
