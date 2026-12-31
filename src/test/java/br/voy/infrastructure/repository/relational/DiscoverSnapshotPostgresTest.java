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

    @org.junit.jupiter.api.BeforeEach
    void clearSnapshots() {
        jdbcTemplate.update("DELETE FROM registration.discover_snapshot");
    }

    @Test
    @DisplayName("Page 2 works after a fresh store and service instance")
    void pageTwoSurvivesRestart() {
        for (int i = 0; i < 21; i++) {
            jdbcTemplate.update(
                    "INSERT INTO registration.place "
                            + "(name, address, latitude, longitude, origin, is_local, visibility, local_score, category, google_types, destination_id) "
                            + "VALUES (?, 'Rua', ?, -50.840, 'OSM', TRUE, 'PUBLISHED', 0.9, 'cafe', 'cafe', "
                            + "(SELECT id FROM registration.destination WHERE slug = 'gramado-canela'))",
                    "Snap " + i,
                    -29.340 - (i * 0.0001));
        }
        NearbyPlaces first =
                discoverPlacesService.discover(new Coordinates(-29.340, -50.840), 2000, null, null);
        String storedIds =
                jdbcTemplate.queryForObject(
                        "SELECT place_ids FROM registration.discover_snapshot", String.class);
        java.util.Set<String> stored =
                new java.util.HashSet<>(java.util.List.of(storedIds.split(",")));
        java.util.List<Long> snapIds =
                jdbcTemplate.queryForList(
                        "SELECT id FROM registration.place WHERE name LIKE 'Snap %'", Long.class);
        assertEquals(21, snapIds.size());
        assertTrue(stored.size() > 20);
        for (Long id : snapIds) {
            assertTrue(stored.contains(String.valueOf(id)));
        }
        DiscoverPlacesService restarted =
                new DiscoverPlacesService(
                        placeRepository,
                        destinationRepository,
                        new DestinationResolver(
                                new br.voy.infrastructure.repository.relational
                                        .JacksonGeoJsonPolygonAdapter()),
                        googleFallbackService,
                        new HardExclusionPolicy(),
                        new LocalRelevanceComparator(),
                        new JdbcDiscoverSnapshotAdapter(jdbcTemplate),
                        new JacksonLocalScoreSignalsAdapter(),
                        br.voy.testsupport.LocalFirstRankers.create(),
                        10000,
                        20,
                        50d,
                        6371d,
                        1800L,
                        5000L);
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
        assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.discover_snapshot WHERE id = 'bad'",
                        Integer.class));
    }

    @Test
    @DisplayName("The snapshot store caps retained rows")
    void capEnforced() {
        jdbcTemplate.update("DELETE FROM registration.discover_snapshot");
        String first =
                snapshotAdapter
                        .put(List.of(1L), List.of(), System.currentTimeMillis() + 30_000L)
                        .orElseThrow();
        for (int i = 1; i < snapshotAdapter.maxSnapshots(); i++) {
            snapshotAdapter.put(List.of((long) i), List.of(), System.currentTimeMillis() + 60_000L);
        }
        assertTrue(
                snapshotAdapter
                        .put(List.of(99L), List.of(), System.currentTimeMillis() + 60_000L)
                        .isPresent());
        assertTrue(snapshotAdapter.get(first, System.currentTimeMillis()).isEmpty());
        Integer count =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.discover_snapshot", Integer.class);
        assertEquals(snapshotAdapter.maxSnapshots(), count);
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
                            + "(name, address, latitude, longitude, origin, is_local, visibility, local_score, category, google_types, destination_id) "
                            + "VALUES (?, 'Rua', ?, -50.850, 'OSM', TRUE, 'PUBLISHED', 0.9, 'cafe', 'cafe', "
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

    @Test
    @DisplayName("Concurrent puts never exceed the snapshot cap")
    void concurrentPutsRespectCap() throws Exception {
        jdbcTemplate.update("DELETE FROM registration.discover_snapshot");
        int cap = snapshotAdapter.maxSnapshots();
        for (int i = 0; i < cap - 5; i++) {
            snapshotAdapter.put(List.of((long) i), List.of(), System.currentTimeMillis() + 60_000L);
        }
        java.util.concurrent.ExecutorService pool =
                java.util.concurrent.Executors.newFixedThreadPool(8);
        java.util.List<java.util.concurrent.Future<?>> futures = new java.util.ArrayList<>();
        for (int i = 0; i < 20; i++) {
            futures.add(
                    pool.submit(
                            () ->
                                    snapshotAdapter.put(
                                            List.of(1L),
                                            List.of(),
                                            System.currentTimeMillis() + 60_000L)));
        }
        for (java.util.concurrent.Future<?> future : futures) {
            future.get();
        }
        pool.shutdown();
        Integer count =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.discover_snapshot", Integer.class);
        assertTrue(count <= cap);
        assertEquals(cap, count);
        jdbcTemplate.update("DELETE FROM registration.discover_snapshot");
    }

    @Test
    @DisplayName("A frozen list longer than 500 ids pages through to the last row")
    void moreThanFiveHundredIdsPageToTheEnd() {
        java.util.List<Long> ids = new java.util.ArrayList<>();
        for (int i = 0; i < 501; i++) {
            Long id =
                    jdbcTemplate.queryForObject(
                            "INSERT INTO registration.place "
                                    + "(name, address, latitude, longitude, origin, is_local, visibility, local_score, category, google_types, destination_id) "
                                    + "VALUES (?, 'Rua', ?, -50.810, 'OSM', TRUE, 'PUBLISHED', 0.9, 'cafe', 'cafe', "
                                    + "(SELECT id FROM registration.destination WHERE slug = 'gramado-canela')) RETURNING id",
                            Long.class,
                            "Wide " + i,
                            -29.320 - (i * 0.00001));
            ids.add(id);
        }
        NearbyPlaces page =
                discoverPlacesService.discover(new Coordinates(-29.320, -50.810), 3000, null, null);
        java.util.Set<Long> seen = new java.util.HashSet<>();
        int pages = 0;
        while (true) {
            pages++;
            for (br.voy.domain.entity.Place place : page.getPlaces()) {
                seen.add(place.getId());
            }
            if (page.getNextTokenPage() == null || page.getNextTokenPage().isBlank()) {
                break;
            }
            page =
                    discoverPlacesService.discover(
                            new Coordinates(-29.320, -50.810), 3000, null, page.getNextTokenPage());
        }
        assertEquals(501, seen.size());
        assertTrue(pages >= 26);
        assertTrue(seen.containsAll(ids));
        String storedIds =
                jdbcTemplate.queryForObject(
                        "SELECT place_ids FROM registration.discover_snapshot", String.class);
        java.util.Set<String> stored =
                new java.util.HashSet<>(java.util.List.of(storedIds.split(",")));
        assertTrue(stored.size() >= 501);
        for (Long id : ids) {
            assertTrue(stored.contains(String.valueOf(id)));
        }
    }

    @Test
    @DisplayName("Snapshot put waits for pg_advisory_xact_lock")
    void putWaitsForAdvisoryLock() throws Exception {
        jdbcTemplate.update("DELETE FROM registration.discover_snapshot");
        try (java.sql.Connection holder =
                java.sql.DriverManager.getConnection(
                        NearbyV2PostgresSupport.jdbcUrl(),
                        NearbyV2PostgresSupport.username(),
                        NearbyV2PostgresSupport.password())) {
            holder.setAutoCommit(false);
            try (var statement = holder.prepareStatement("SELECT pg_advisory_xact_lock(?)")) {
                statement.setLong(1, JdbcDiscoverSnapshotAdapter.SNAPSHOT_LOCK_KEY);
                statement.execute();
            }
            java.util.concurrent.ExecutorService pool =
                    java.util.concurrent.Executors.newSingleThreadExecutor();
            java.util.concurrent.Future<java.util.Optional<String>> pending =
                    pool.submit(
                            () ->
                                    snapshotAdapter.put(
                                            List.of(1L),
                                            List.of(),
                                            System.currentTimeMillis() + 60_000L));
            Thread.sleep(400L);
            assertFalse(pending.isDone());
            holder.commit();
            assertTrue(pending.get(5, java.util.concurrent.TimeUnit.SECONDS).isPresent());
            pool.shutdownNow();
        }
        jdbcTemplate.update("DELETE FROM registration.discover_snapshot");
    }
}
