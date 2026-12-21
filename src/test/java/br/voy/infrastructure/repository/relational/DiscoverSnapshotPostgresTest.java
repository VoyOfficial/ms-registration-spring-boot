package br.voy.infrastructure.repository.relational;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.domain.entity.Coordinates;
import br.voy.domain.entity.NearbyPlaces;
import br.voy.domain.exception.InvalidDiscoverPaginationTokenException;
import br.voy.domain.ports.GooglePlacesPort;
import br.voy.domain.repository.DestinationRepository;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.service.DestinationResolver;
import br.voy.domain.service.DiscoverPlacesService;
import br.voy.domain.service.GoogleFallbackService;
import br.voy.domain.service.HardExclusionPolicy;
import br.voy.domain.service.LocalRelevanceComparator;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
class DiscoverSnapshotPostgresTest {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private PlaceRepository placeRepository;
    @Autowired private DestinationRepository destinationRepository;
    @Autowired private GoogleFallbackService googleFallbackService;
    @Autowired private DiscoverPlacesService discoverPlacesService;
    @Autowired private JdbcDiscoverSnapshotAdapter snapshotAdapter;

    @MockBean private GooglePlacesPort googlePlacesPort;

    @Test
    @DisplayName("Page 2 works after a fresh store and service instance")
    void pageTwoSurvivesRestart() {
        for (int i = 0; i < 21; i++) {
            jdbcTemplate.update(
                    "INSERT INTO registration.place "
                            + "(name, address, latitude, longitude, origin, is_local, visibility, local_score, destination_id) "
                            + "VALUES (?, 'Rua', ?, -50.840, 'OSM', TRUE, 'PUBLISHED', 0.9, "
                            + "(SELECT id FROM registration.destination WHERE slug = 'gramado-canela'))",
                    "Snap " + i,
                    -29.340 - (i * 0.0001));
        }
        NearbyPlaces first =
                discoverPlacesService.discover(new Coordinates(-29.340, -50.840), 2000, null, null);
        DiscoverPlacesService restarted =
                new DiscoverPlacesService(
                        placeRepository,
                        destinationRepository,
                        new DestinationResolver(),
                        googleFallbackService,
                        new HardExclusionPolicy(),
                        new LocalRelevanceComparator(),
                        new JdbcDiscoverSnapshotAdapter(jdbcTemplate),
                        10000,
                        20,
                        50d,
                        6371d,
                        1800L);
        NearbyPlaces second =
                restarted.discover(
                        new Coordinates(-29.340, -50.840), 2000, null, first.getNextTokenPage());
        assertEquals(20, first.getPlaces().size());
        assertFalse(second.getPlaces().isEmpty());
    }

    @Test
    @DisplayName("An expired snapshot is rejected")
    void expiredSnapshotRejected() {
        jdbcTemplate.update(
                "INSERT INTO registration.discover_snapshot (id, place_ids, expires_at) VALUES ('old', '1,2', NOW() - INTERVAL '1 hour')");
        assertTrue(snapshotAdapter.get("old", System.currentTimeMillis()).isEmpty());
        assertTrue(snapshotAdapter.get("missing", System.currentTimeMillis()).isEmpty());
        jdbcTemplate.update(
                "INSERT INTO registration.discover_snapshot (id, place_ids, last_resort_ids, expires_at) VALUES ('bad', 'nope', '', NOW() + INTERVAL '1 hour')");
        assertTrue(snapshotAdapter.get("bad", System.currentTimeMillis()).isEmpty());
    }

    @Test
    @DisplayName("The snapshot store caps retained rows")
    void capEnforced() {
        jdbcTemplate.update("DELETE FROM registration.discover_snapshot");
        String first =
                snapshotAdapter
                        .put(List.of(1L), List.of(), System.currentTimeMillis() + 60_000L)
                        .orElseThrow();
        for (int i = 1; i < br.voy.domain.ports.DiscoverSnapshotPort.MAX_SNAPSHOTS; i++) {
            snapshotAdapter.put(List.of((long) i), List.of(), System.currentTimeMillis() + 60_000L);
        }
        assertTrue(
                snapshotAdapter
                        .put(List.of(99L), List.of(), System.currentTimeMillis() + 60_000L)
                        .isEmpty());
        assertTrue(snapshotAdapter.get(first, System.currentTimeMillis()).isPresent());
        Integer count =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.discover_snapshot", Integer.class);
        assertEquals(br.voy.domain.ports.DiscoverSnapshotPort.MAX_SNAPSHOTS, count);
        snapshotAdapter.purgeExpired(System.currentTimeMillis() + 120_000L);
        assertEquals(
                0,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.discover_snapshot", Integer.class));
    }

    @Test
    @DisplayName("A token whose snapshot expired is 422")
    void expiredTokenSnapshotRejected() {
        for (int i = 0; i < 21; i++) {
            jdbcTemplate.update(
                    "INSERT INTO registration.place "
                            + "(name, address, latitude, longitude, origin, is_local, visibility, local_score, destination_id) "
                            + "VALUES (?, 'Rua', ?, -50.850, 'OSM', TRUE, 'PUBLISHED', 0.9, "
                            + "(SELECT id FROM registration.destination WHERE slug = 'gramado-canela'))",
                    "Expire " + i,
                    -29.350 - (i * 0.0001));
        }
        NearbyPlaces first =
                discoverPlacesService.discover(new Coordinates(-29.350, -50.850), 2000, null, null);
        jdbcTemplate.update(
                "UPDATE registration.discover_snapshot SET expires_at = NOW() - INTERVAL '1 minute'");
        assertThrows(
                InvalidDiscoverPaginationTokenException.class,
                () ->
                        discoverPlacesService.discover(
                                new Coordinates(-29.350, -50.850),
                                2000,
                                null,
                                first.getNextTokenPage()));
    }
}
