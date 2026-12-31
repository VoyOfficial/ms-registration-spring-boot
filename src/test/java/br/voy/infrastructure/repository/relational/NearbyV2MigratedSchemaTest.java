package br.voy.infrastructure.repository.relational;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import br.voy.domain.entity.Coordinates;
import br.voy.domain.entity.DedupCandidate;
import br.voy.domain.entity.DedupState;
import br.voy.domain.entity.NearbyPlaces;
import br.voy.domain.entity.OpenPlaceRecord;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceDetails;
import br.voy.domain.entity.PlaceOrigin;
import br.voy.domain.entity.PlaceSource;
import br.voy.domain.entity.PlaceVisibility;
import br.voy.domain.ports.CurrentUserPort;
import br.voy.domain.ports.GooglePlacesPort;
import br.voy.domain.repository.DedupCandidateRepository;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.repository.TouristHotspotRepository;
import br.voy.domain.service.CoverageReportService;
import br.voy.domain.service.CurationService;
import br.voy.domain.service.DiscoverPlacesService;
import br.voy.domain.service.EntityResolutionService;
import br.voy.domain.service.GoogleRevalidationService;
import br.voy.domain.service.LocalScoreCalculator;
import br.voy.domain.service.OpenDataIngestionService;
import br.voy.domain.service.PlacePersistService;
import br.voy.domain.service.RecommendationSeedPolicy;
import br.voy.domain.utils.GeoCalculator;
import br.voy.infrastructure.job.GoogleRevalidationJob;
import br.voy.infrastructure.job.LocalScoreRecomputeJob;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
class NearbyV2MigratedSchemaTest {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @Autowired private OpenDataIngestionService openDataIngestionService;
    @Autowired private CurationService curationService;
    @Autowired private PlaceRepository placeRepository;
    @Autowired private TouristHotspotRepository touristHotspotRepository;
    @Autowired private LocalScoreCalculator localScoreCalculator;
    @Autowired private GoogleRevalidationService googleRevalidationService;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private EntityResolutionService entityResolutionService;
    @Autowired private DedupCandidateRepository dedupCandidateRepository;
    @Autowired private DiscoverPlacesService discoverPlacesService;
    @Autowired private CoverageReportService coverageReportService;
    @Autowired private PlacePersistService placePersistService;
    @Autowired private Environment environment;
    @Autowired private RecommendationSeedPolicy recommendationSeedPolicy;
    @Autowired private br.voy.infrastructure.job.EntityResolutionJob entityResolutionJob;

    @MockBean private GooglePlacesPort googlePlacesPort;
    @MockBean private CurrentUserPort currentUserPort;

    @Test
    @DisplayName("LocalScore and recommendation seed bind under voy.places")
    void placesConfigBinds() {
        assertEquals("0.65", environment.getProperty("voy.places.local-score.active-weight"));
        assertEquals("800", environment.getProperty("voy.places.local-score.hotspot-d0-meters"));
        assertEquals("false", environment.getProperty("voy.places.recommendations.seed.enabled"));
        assertEquals("0.8", environment.getProperty("voy.places.recommendations.seed.min-score"));
        assertEquals(Boolean.FALSE, recommendationSeedPolicy.isEnabled());
        assertEquals("5000", environment.getProperty("voy.places.fallback.timeout-ms"));
        assertEquals(
                "https://terra.tripadvisor.com/api",
                environment.getProperty("voy.places.tripadvisor.base-url"));
    }

    @Test
    @DisplayName("Open-data ingest persists address and destination on the migrated place table")
    void openDataInsertSatisfiesNotNull() {
        int created =
                openDataIngestionService.ingest(
                        List.of(
                                OpenPlaceRecord.builder()
                                        .externalId("schema-osm-1")
                                        .name("Schema Osm")
                                        .latitude(-29.48)
                                        .longitude(-50.95)
                                        .category("cafe")
                                        .source(PlaceSource.OSM)
                                        .build()),
                        null,
                        0d);

        assertEquals(1, created);
        jdbcTemplate.query(
                "SELECT place.address, place.destination_id, place.origin "
                        + "FROM registration.place place "
                        + "JOIN registration.place_source_link link ON link.place_id = place.id "
                        + "WHERE link.source = 'OSM' AND link.external_id = 'schema-osm-1'",
                rs -> {
                    assertTrue(rs.next());
                    assertNotNull(rs.getString("address"));
                    assertNotNull(rs.getObject("destination_id"));
                    assertEquals("OSM", rs.getString("origin"));
                    return null;
                });
    }

    @Test
    @DisplayName("Curator create persists address, destination and place_curation")
    void curatorCreateSatisfiesNotNull() {
        Long userId =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.\"user\" "
                                + "(name, surname, phone, date_birth, sex, marital_status, city, state, cpf, occupation) "
                                + "VALUES ('Ana', 'Silva', '54000000000000', TIMESTAMP '1990-01-01', "
                                + "'MALE', 'SINGLE', 'City', 'RS', '12345678901', 'Guide') RETURNING id",
                        Long.class);
        jdbcTemplate.update(
                "INSERT INTO registration.curator (user_id, active) VALUES (?, TRUE)", userId);
        jdbcTemplate.update(
                "INSERT INTO registration.user_role (user_id, role_id) "
                        + "SELECT ?, id FROM registration.role WHERE name = 'CURATOR'",
                userId);
        when(currentUserPort.getCurrentUserId()).thenReturn(userId);

        Place saved =
                curationService.curate(
                        Place.builder()
                                .name("Schema Curator")
                                .latitude(-29.30)
                                .longitude(-50.80)
                                .googleTypes("cafe")
                                .category("cafe")
                                .build(),
                        "LOCAL",
                        "pond",
                        null);

        assertTrue(saved.isLocal());
        assertNotNull(saved.getAddress());
        assertNotNull(saved.getDestinationId());
        Integer curations =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place_curation WHERE place_id = ?",
                        Integer.class,
                        saved.getId());
        assertEquals(1, curations);
    }

    @Test
    @DisplayName("The recompute job persists a nonzero hotspot signal from tourist_hotspot")
    void recomputePersistsHotspot() {
        jdbcTemplate.update("DELETE FROM registration.tourist_hotspot");
        jdbcTemplate.update(
                "INSERT INTO registration.tourist_hotspot "
                        + "(destination_id, name, latitude, longitude, radius_meters, weight) "
                        + "SELECT id, 'Lago', -29.500, -51.000, 200, 1 "
                        + "FROM registration.destination WHERE slug = 'gramado-canela'");
        Place place =
                placeRepository.savePlace(
                        Place.builder()
                                .name("Schema Score")
                                .address("Rua Score")
                                .latitude(-29.482)
                                .longitude(-51.000)
                                .origin(PlaceOrigin.OSM)
                                .local(false)
                                .visibility(PlaceVisibility.PUBLISHED)
                                .googleTypes("cafe")
                                .category("cafe")
                                .build());

        new LocalScoreRecomputeJob(localScoreCalculator, placeRepository, touristHotspotRepository)
                .run();

        String signals =
                jdbcTemplate.queryForObject(
                        "SELECT local_score_signals FROM registration.place WHERE id = ?",
                        String.class,
                        place.getId());
        Double score =
                jdbcTemplate.queryForObject(
                        "SELECT local_score FROM registration.place WHERE id = ?",
                        Double.class,
                        place.getId());
        assertNotNull(score);
        assertTrue(score > 0d);
        Matcher hotspot = Pattern.compile("\"hotspot\":\\s*([0-9.]+)").matcher(signals);
        assertTrue(hotspot.find());
        assertTrue(Double.parseDouble(hotspot.group(1)) > 0.05d);
        double meters =
                GeoCalculator.haversineKm(-29.482, -51.000, -29.500, -51.000, 6371d) * 1000d;
        String expected =
                BigDecimal.valueOf(localScoreCalculator.hotspotSignal(meters)).toPlainString();
        assertEquals(expected, hotspot.group(1));
        assertTrue(expected.substring(expected.indexOf('.') + 1).length() > 3);
        assertTrue(signals.contains("\"localShare\":0") || signals.contains("\"localShare\": 0"));
    }

    @Test
    @DisplayName("Revalidation writes destination_id and refreshes an expired Google row")
    void revalidationRefreshesExpiredRow() {
        jdbcTemplate.update(
                "INSERT INTO registration.place (name, address, latitude, longitude, google_place_id, "
                        + "origin, is_local, em_observacao, visibility, is_chain, permanently_closed, "
                        + "google_expires_at) VALUES ('Legacy Google', 'Rua Velha', -29.40, -50.90, "
                        + "'ChIJ-schema-expired', 'GOOGLE', FALSE, FALSE, 'PUBLISHED', FALSE, FALSE, "
                        + "NOW() - INTERVAL '2 days')");
        when(googlePlacesPort.getPlaceDetailsWithoutPhotos("ChIJ-schema-expired"))
                .thenReturn(
                        PlaceDetails.builder()
                                .rating(4.2f)
                                .address("Rua Nova")
                                .userRatingsTotal(3)
                                .permanentlyClosed(true)
                                .build());

        int refreshed = new GoogleRevalidationJob(googleRevalidationService, placeRepository).run();

        assertTrue(refreshed >= 1);
        jdbcTemplate.query(
                "SELECT destination_id, rating, google_expires_at > NOW() AS fresh, permanently_closed "
                        + "FROM registration.place WHERE google_place_id = 'ChIJ-schema-expired'",
                rs -> {
                    assertTrue(rs.next());
                    assertNotNull(rs.getObject("destination_id"));
                    assertEquals(4.2f, rs.getFloat("rating"));
                    assertTrue(rs.getBoolean("fresh"));
                    assertTrue(rs.getBoolean("permanently_closed"));
                    return null;
                });
    }

    @Test
    @DisplayName("Upsert copies blank photo and types and writes Google closed status both ways")
    void upsertFillsBlankGoogleFields() {
        Long id =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place (name, address, latitude, longitude, google_place_id, origin, visibility, permanently_closed) "
                                + "VALUES ('Blank Fields', 'Rua', -29.37, -50.87, 'ChIJ-blank-fields', 'GOOGLE', 'PUBLISHED', FALSE) RETURNING id",
                        Long.class);
        placePersistService.upsertPreservingOrigin(
                Place.builder()
                        .googlePlaceId("ChIJ-blank-fields")
                        .name("Blank Fields")
                        .latitude(-29.37)
                        .longitude(-50.87)
                        .principalPhoto("blank-ref")
                        .googleTypes("cafe")
                        .permanentlyClosed(true)
                        .origin(PlaceOrigin.GOOGLE)
                        .build());
        assertEquals(
                "blank-ref",
                jdbcTemplate.queryForObject(
                        "SELECT principal_photo FROM registration.place WHERE id = ?",
                        String.class,
                        id));
        assertEquals(
                "cafe",
                jdbcTemplate.queryForObject(
                        "SELECT google_types FROM registration.place WHERE id = ?",
                        String.class,
                        id));
        assertEquals(
                Boolean.TRUE,
                jdbcTemplate.queryForObject(
                        "SELECT permanently_closed FROM registration.place WHERE id = ?",
                        Boolean.class,
                        id));
        placePersistService.upsertPreservingOrigin(
                Place.builder()
                        .googlePlaceId("ChIJ-blank-fields")
                        .name("Blank Fields")
                        .latitude(-29.37)
                        .longitude(-50.87)
                        .permanentlyClosed(false)
                        .origin(PlaceOrigin.GOOGLE)
                        .googleTypes("cafe")
                        .category("cafe")
                        .build());
        assertEquals(
                Boolean.FALSE,
                jdbcTemplate.queryForObject(
                        "SELECT permanently_closed FROM registration.place WHERE id = ?",
                        Boolean.class,
                        id));
    }

    @Test
    @DisplayName("Revalidation writes Google closed status in both directions")
    void revalidationWritesCurrentClosedStatus() {
        jdbcTemplate.update(
                "UPDATE registration.destination SET coverage_verified_at = NOW() WHERE slug = 'gramado-canela'");
        jdbcTemplate.update(
                "INSERT INTO registration.place (name, address, latitude, longitude, google_place_id, "
                        + "origin, visibility, permanently_closed, destination_id, google_expires_at) "
                        + "VALUES ('Closed Then Open', 'Rua', -29.40, -50.90, 'ChIJ-reopen', 'GOOGLE', 'PUBLISHED', TRUE, "
                        + "(SELECT id FROM registration.destination WHERE slug = 'gramado-canela'), NOW() - INTERVAL '2 days')");
        jdbcTemplate.update(
                "INSERT INTO registration.place (name, address, latitude, longitude, google_place_id, "
                        + "origin, visibility, permanently_closed, destination_id, google_expires_at) "
                        + "VALUES ('Open Then Closed', 'Rua', -29.41, -50.91, 'ChIJ-close', 'GOOGLE', 'PUBLISHED', FALSE, "
                        + "(SELECT id FROM registration.destination WHERE slug = 'gramado-canela'), NOW() - INTERVAL '2 days')");
        when(googlePlacesPort.getPlaceDetailsWithoutPhotos("ChIJ-reopen"))
                .thenReturn(PlaceDetails.builder().permanentlyClosed(false).rating(4.0f).build());
        when(googlePlacesPort.getPlaceDetailsWithoutPhotos("ChIJ-close"))
                .thenReturn(PlaceDetails.builder().permanentlyClosed(true).rating(4.0f).build());
        jdbcTemplate.update(
                "INSERT INTO registration.place (name, address, latitude, longitude, google_place_id, "
                        + "origin, visibility, permanently_closed, destination_id, google_expires_at) "
                        + "VALUES ('Unknown Stays Closed', 'Rua', -29.42, -50.92, 'ChIJ-unknown-reval', 'GOOGLE', 'PUBLISHED', TRUE, "
                        + "(SELECT id FROM registration.destination WHERE slug = 'gramado-canela'), NOW() - INTERVAL '2 days')");
        when(googlePlacesPort.getPlaceDetailsWithoutPhotos("ChIJ-unknown-reval"))
                .thenReturn(PlaceDetails.builder().rating(4.0f).build());

        new GoogleRevalidationJob(googleRevalidationService, placeRepository).run();

        assertEquals(
                Boolean.FALSE,
                jdbcTemplate.queryForObject(
                        "SELECT permanently_closed FROM registration.place WHERE google_place_id = 'ChIJ-reopen'",
                        Boolean.class));
        assertEquals(
                Boolean.TRUE,
                jdbcTemplate.queryForObject(
                        "SELECT permanently_closed FROM registration.place WHERE google_place_id = 'ChIJ-close'",
                        Boolean.class));
        assertEquals(
                Boolean.TRUE,
                jdbcTemplate.queryForObject(
                        "SELECT permanently_closed FROM registration.place WHERE google_place_id = 'ChIJ-unknown-reval'",
                        Boolean.class));
    }

    @Test
    @DisplayName(
            "Closed status stays unknown-safe across explicit closed, open, and missing Google status")
    void closedStatusIsUnknownSafe() {
        Long closedId =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place (name, address, latitude, longitude, google_place_id, origin, visibility, permanently_closed) "
                                + "VALUES ('Unknown Closed', 'Rua', -29.37, -50.87, 'ChIJ-unknown-closed', 'OSM', 'PUBLISHED', TRUE) RETURNING id",
                        Long.class);
        placePersistService.upsertPreservingOrigin(
                Place.builder()
                        .googlePlaceId("ChIJ-unknown-closed")
                        .name("Unknown Closed")
                        .latitude(-29.37)
                        .longitude(-50.87)
                        .origin(PlaceOrigin.OSM)
                        .googleTypes("cafe")
                        .category("cafe")
                        .build());
        assertEquals(
                Boolean.TRUE,
                jdbcTemplate.queryForObject(
                        "SELECT permanently_closed FROM registration.place WHERE id = ?",
                        Boolean.class,
                        closedId));

        Place existing = placeRepository.findPlaceById(closedId).orElseThrow();
        placePersistService.upsertPreservingOrigin(existing.toBuilder().rating(4.1f).build());
        assertEquals(
                Boolean.TRUE,
                jdbcTemplate.queryForObject(
                        "SELECT permanently_closed FROM registration.place WHERE id = ?",
                        Boolean.class,
                        closedId));

        placePersistService.upsertPreservingOrigin(
                placeRepository.findPlaceById(closedId).orElseThrow().toBuilder()
                        .rating(4.1f)
                        .permanentlyClosed(false)
                        .build());
        assertEquals(
                Boolean.FALSE,
                jdbcTemplate.queryForObject(
                        "SELECT permanently_closed FROM registration.place WHERE id = ?",
                        Boolean.class,
                        closedId));

        placePersistService.upsertPreservingOrigin(
                placeRepository.findPlaceById(closedId).orElseThrow().toBuilder()
                        .rating(4.1f)
                        .permanentlyClosed(true)
                        .build());
        assertEquals(
                Boolean.TRUE,
                jdbcTemplate.queryForObject(
                        "SELECT permanently_closed FROM registration.place WHERE id = ?",
                        Boolean.class,
                        closedId));
    }

    @Test
    @DisplayName("Upsert keeps a stored Google id when the incoming id is different")
    void upsertKeepsStoredGooglePlaceId() {
        Long id =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place (name, address, latitude, longitude, google_place_id, origin, visibility) "
                                + "VALUES ('Keep Google Id', 'Rua', -29.37, -50.87, 'ChIJ-stored-keep', 'OSM', 'PUBLISHED') RETURNING id",
                        Long.class);
        placePersistService.upsertPreservingOrigin(
                Place.builder()
                        .id(id)
                        .googlePlaceId("ChIJ-incoming-other")
                        .name("Keep Google Id")
                        .latitude(-29.37)
                        .longitude(-50.87)
                        .origin(PlaceOrigin.OSM)
                        .googleTypes("cafe")
                        .category("cafe")
                        .build());
        assertEquals(
                "ChIJ-stored-keep",
                jdbcTemplate.queryForObject(
                        "SELECT google_place_id FROM registration.place WHERE id = ?",
                        String.class,
                        id));
        assertEquals(
                0,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE google_place_id = 'ChIJ-incoming-other'",
                        Integer.class));
    }

    @Test
    @DisplayName("Recompute clears a stale LocalScore when every persistable signal is gone")
    void recomputeClearsStaleScore() {
        jdbcTemplate.update("DELETE FROM registration.tourist_hotspot");
        Long id =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place (name, address, latitude, longitude, origin, is_local, is_chain, category, visibility, local_score, local_score_signals, destination_id) "
                                + "VALUES ('Stale Score', 'Rua', -29.37, -50.87, 'GOOGLE', FALSE, TRUE, NULL, 'PUBLISHED', 0.910, '{\"curator\":0}'::json, "
                                + "(SELECT id FROM registration.destination WHERE slug = 'gramado-canela')) RETURNING id",
                        Long.class);
        new LocalScoreRecomputeJob(localScoreCalculator, placeRepository, touristHotspotRepository)
                .run();
        assertNull(
                jdbcTemplate.queryForObject(
                        "SELECT local_score FROM registration.place WHERE id = ?",
                        Double.class,
                        id));
    }

    @Test
    @DisplayName("Batch review keeps already published review-band places published")
    void batchReviewHidesReviewBandPair() {
        Place older = placeRepository.savePlace(published("abcdef", "shop", false, -29.51, -51.01));
        Place newer = placeRepository.savePlace(published("abxxef", "shop", false, -29.51, -51.01));

        assertTrue(entityResolutionService.resolveStoredPair(older.getId(), newer.getId()));

        assertEquals("PUBLISHED", visibility(newer.getId()));
        assertEquals("PUBLISHED", visibility(older.getId()));
        assertEquals(
                "PENDING_REVIEW",
                jdbcTemplate.queryForObject(
                        "SELECT state FROM registration.place_dedup_candidate "
                                + "WHERE place_low_id = ? AND place_high_id = ?",
                        String.class,
                        Math.min(older.getId(), newer.getId()),
                        Math.max(older.getId(), newer.getId())));

        Place plain =
                placeRepository.savePlace(published("Merge Plain", "plain", false, -29.49, -50.99));
        Place local =
                placeRepository.savePlace(published("Merge Local", "local", true, -29.49, -50.991));
        long low = Math.min(plain.getId(), local.getId());
        long high = Math.max(plain.getId(), local.getId());
        DedupCandidate candidate =
                dedupCandidateRepository.save(
                        DedupCandidate.builder()
                                .placeAId(plain.getId())
                                .placeBId(local.getId())
                                .placeLowId(low)
                                .placeHighId(high)
                                .score(0.7d)
                                .state(DedupState.PENDING_REVIEW)
                                .createdAt(LocalDateTime.now())
                                .build());

        var merged =
                entityResolutionService.merge(
                        placeRepository.findPlaceById(plain.getId()).orElseThrow(),
                        placeRepository.findPlaceById(local.getId()).orElseThrow(),
                        java.util.List.of());
        placeRepository.savePlace(merged.getSurvivor());
        placeRepository.savePlace(merged.getMerged());
        dedupCandidateRepository.save(
                candidate.toBuilder().state(DedupState.MERGED).resolvedBy(1L).build());

        assertEquals(
                Boolean.TRUE,
                jdbcTemplate.queryForObject(
                        "SELECT is_local FROM registration.place WHERE id = ?",
                        Boolean.class,
                        low));
    }

    @Test
    @DisplayName("Discover sorts a Google fallback ahead of an observation row")
    void fallbackSortsBeforeObservation() {
        jdbcTemplate.update(
                "UPDATE registration.destination SET coverage_verified_at = NOW() "
                        + "WHERE slug = (SELECT slug FROM registration.destination ORDER BY id LIMIT 1)");
        Place observation =
                placeRepository.savePlace(
                        published("Observation Row", "lookout", false, -29.52, -51.02).toBuilder()
                                .inObservation(true)
                                .build());
        when(googlePlacesPort.getNearbyPlacesWithoutPhotos(any(), any(), any(), any()))
                .thenReturn(
                        new NearbyPlaces(
                                List.of(
                                        Place.builder()
                                                .name("Fallback Row")
                                                .latitude(-29.52)
                                                .longitude(-51.02)
                                                .address("Rua Fallback")
                                                .visibility(PlaceVisibility.PUBLISHED)
                                                .googleTypes("cafe")
                                                .category("cafe")
                                                .build()),
                                null));

        List<Place> page =
                discoverPlacesService
                        .discover(new Coordinates(-29.52, -51.02), 800, null, null)
                        .getPlaces();

        int fallbackAt = indexOf(page, "Fallback Row");
        int observationAt = indexOf(page, observation.getName());
        assertTrue(fallbackAt >= 0);
        assertTrue(observationAt >= 0);
        assertTrue(fallbackAt < observationAt);
    }

    @Test
    @DisplayName("Score at least 0.85 writes merged_into_id on the migrated schema")
    void autoMergeWritesMergedIntoId() {
        Place older =
                placeRepository.savePlace(
                        published("padaria central", "bakery", false, -29.53, -51.03));
        Place newer =
                placeRepository.savePlace(
                        published("padaria central", "bakery", false, -29.53, -51.03));
        assertTrue(entityResolutionService.score(older, newer) >= 0.85d);

        entityResolutionJob.run();

        Long merged =
                jdbcTemplate.queryForObject(
                        "SELECT merged_into_id FROM registration.place WHERE id = ?",
                        Long.class,
                        Math.max(older.getId(), newer.getId()));
        assertEquals(Math.min(older.getId(), newer.getId()), merged);
    }

    @Test
    @DisplayName("Score below 0.65 records KEPT_SEPARATE on the migrated schema")
    void lowScoreRecordsKeptSeparate() {
        Place left = placeRepository.savePlace(published("aaaa", "cafe", false, -29.54, -51.04));
        Place right =
                placeRepository.savePlace(published("bbbb", "lodging", false, -29.54, -51.04));
        assertTrue(entityResolutionService.score(left, right) < 0.65d);

        entityResolutionJob.run();

        assertEquals(
                "KEPT_SEPARATE",
                jdbcTemplate.queryForObject(
                        "SELECT state FROM registration.place_dedup_candidate "
                                + "WHERE place_low_id = ? AND place_high_id = ?",
                        String.class,
                        Math.min(left.getId(), right.getId()),
                        Math.max(left.getId(), right.getId())));
        assertNull(
                jdbcTemplate.queryForObject(
                        "SELECT merged_into_id FROM registration.place WHERE id = ?",
                        Long.class,
                        left.getId()));
    }

    @Test
    @DisplayName("Ingestion hides the newly arrived review-band record")
    void ingestHidesReviewBandArrival() {
        openDataIngestionService.ingest(
                List.of(
                        OpenPlaceRecord.builder()
                                .externalId("review-osm-1")
                                .name("rvwabc")
                                .latitude(-29.55)
                                .longitude(-51.05)
                                .category("shop")
                                .source(PlaceSource.OSM)
                                .build()),
                null,
                0d);
        openDataIngestionService.ingest(
                List.of(
                        OpenPlaceRecord.builder()
                                .externalId("review-fsq-1")
                                .name("rvwxxc")
                                .latitude(-29.55)
                                .longitude(-51.05)
                                .category("shop")
                                .source(PlaceSource.FSQ_OS)
                                .build()),
                null,
                0d);
        assertEquals(
                "PENDING_REVIEW",
                jdbcTemplate.queryForObject(
                        "SELECT visibility FROM registration.place WHERE name = 'rvwxxc'",
                        String.class));
        assertEquals(
                "PUBLISHED",
                jdbcTemplate.queryForObject(
                        "SELECT visibility FROM registration.place WHERE name = 'rvwabc'",
                        String.class));
        assertEquals(
                "PENDING_REVIEW",
                jdbcTemplate.queryForObject(
                        "SELECT candidate.state FROM registration.place_dedup_candidate candidate "
                                + "JOIN registration.place left_place ON left_place.id = candidate.place_low_id "
                                + "JOIN registration.place right_place ON right_place.id = candidate.place_high_id "
                                + "WHERE left_place.name IN ('rvwabc','rvwxxc') AND right_place.name IN ('rvwabc','rvwxxc')",
                        String.class));
    }

    @Test
    @DisplayName("Dedup pairs an east-west neighbour about 470 m apart at Gramado latitude")
    void dedupPairsEastWestNeighbour() {
        Place west =
                placeRepository.savePlace(
                        published("padaria leste", "bakery", false, -29.378, -50.8760));
        Place east =
                placeRepository.savePlace(
                        published("padaria leste", "bakery", false, -29.378, -50.8712));
        entityResolutionService.resolveIncoming(east);
        assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place_dedup_candidate "
                                + "WHERE place_low_id = ? AND place_high_id = ?",
                        Integer.class,
                        Math.min(west.getId(), east.getId()),
                        Math.max(west.getId(), east.getId())));
    }

    @Test
    @DisplayName("Batch dedup leaves already published review-band places published")
    void batchDedupDoesNotUnpublish() {
        long older =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place "
                                + "(name, address, latitude, longitude, origin, visibility, category, destination_id) "
                                + "VALUES ('abcdef', 'Rua', -29.41, -50.91, 'OSM', 'PUBLISHED', 'shop', "
                                + "(SELECT id FROM registration.destination WHERE slug = 'gramado-canela')) RETURNING id",
                        Long.class);
        long newer =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place "
                                + "(name, address, latitude, longitude, origin, visibility, category, destination_id) "
                                + "VALUES ('abxxef', 'Rua', -29.41, -50.91, 'FSQ_OS', 'PUBLISHED', 'shop', "
                                + "(SELECT id FROM registration.destination WHERE slug = 'gramado-canela')) RETURNING id",
                        Long.class);
        entityResolutionJob.run();
        assertEquals(
                "PUBLISHED",
                jdbcTemplate.queryForObject(
                        "SELECT visibility FROM registration.place WHERE id = ?",
                        String.class,
                        older));
        assertEquals(
                "PUBLISHED",
                jdbcTemplate.queryForObject(
                        "SELECT visibility FROM registration.place WHERE id = ?",
                        String.class,
                        newer));
    }

    @Test
    @DisplayName("Coverage stamps when one open source is present and skips an empty sample")
    void emptyCoverageDoesNotStamp() {
        String slug =
                jdbcTemplate.queryForObject(
                        "SELECT slug FROM registration.destination ORDER BY id LIMIT 1",
                        String.class);
        jdbcTemplate.update(
                "UPDATE registration.destination SET coverage_verified_at = NULL, coverage_rates = NULL "
                        + "WHERE slug = ?",
                slug);

        coverageReportService.verifyAndStore(slug, Map.of());
        assertNull(verifiedAt(slug));

        coverageReportService.verifyAndStore(slug, Map.of("OSM", 0.4d));
        assertNotNull(verifiedAt(slug));

        jdbcTemplate.update(
                "UPDATE registration.destination SET coverage_verified_at = NULL, coverage_rates = NULL "
                        + "WHERE slug = ?",
                slug);
        coverageReportService.verifyAndStore(
                slug, Map.of("OSM", 0.4d, "FSQ_OS", 0.5d, "CADASTUR", 0.6d));
        assertNotNull(verifiedAt(slug));
        String rates =
                jdbcTemplate.queryForObject(
                        "SELECT coverage_rates FROM registration.destination WHERE slug = ?",
                        String.class,
                        slug);
        assertTrue(rates.contains("OSM=0.4"));
        assertTrue(rates.contains("FSQ_OS=0.5"));
        assertTrue(rates.contains("CADASTUR=0.6"));
    }

    @Test
    @DisplayName("A curator create stores the source link so a later ingest does not duplicate it")
    void curatorLinkBlocksDuplicateIngest() {
        Long userId =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.\"user\" "
                                + "(name, surname, phone, date_birth, sex, marital_status, city, state, cpf, occupation) "
                                + "VALUES ('Lia', 'Costa', '54000000000001', TIMESTAMP '1991-02-02', "
                                + "'FEMALE', 'SINGLE', 'City', 'RS', '10987654321', 'Guide') RETURNING id",
                        Long.class);
        jdbcTemplate.update(
                "INSERT INTO registration.curator (user_id, active) VALUES (?, TRUE)", userId);
        jdbcTemplate.update(
                "INSERT INTO registration.user_role (user_id, role_id) "
                        + "SELECT ?, id FROM registration.role WHERE name = 'CURATOR'",
                userId);
        when(currentUserPort.getCurrentUserId()).thenReturn(userId);
        curationService.curate(
                Place.builder().name("Linked Cafe").latitude(-29.33).longitude(-50.82).build(),
                "LOCAL",
                "known",
                "OSM:schema-link-node");

        int created =
                openDataIngestionService.ingest(
                        List.of(
                                OpenPlaceRecord.builder()
                                        .externalId("schema-link-node")
                                        .name("Linked Cafe")
                                        .latitude(-29.33)
                                        .longitude(-50.82)
                                        .category("cafe")
                                        .source(PlaceSource.OSM)
                                        .build()),
                        null,
                        0d);

        assertEquals(0, created);
        Integer links =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place_source_link "
                                + "WHERE source = 'OSM' AND external_id = 'schema-link-node'",
                        Integer.class);
        assertEquals(1, links);
    }

    @Test
    @DisplayName("A non-LOCAL curator verdict stays on the migrated schema without is_local")
    void nonLocalVerdictDoesNotSetIsLocal() {
        Long userId =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.\"user\" "
                                + "(name, surname, phone, date_birth, sex, marital_status, city, state, cpf, occupation) "
                                + "VALUES ('Nia', 'Lopes', '54000000000002', TIMESTAMP '1992-03-03', "
                                + "'FEMALE', 'SINGLE', 'City', 'RS', '10987654322', 'Guide') RETURNING id",
                        Long.class);
        jdbcTemplate.update(
                "INSERT INTO registration.curator (user_id, active) VALUES (?, TRUE)", userId);
        jdbcTemplate.update(
                "INSERT INTO registration.user_role (user_id, role_id) "
                        + "SELECT ?, id FROM registration.role WHERE name = 'CURATOR'",
                userId);
        when(currentUserPort.getCurrentUserId()).thenReturn(userId);

        Place saved =
                curationService.curate(
                        Place.builder()
                                .name("Schema Not Local")
                                .latitude(-29.31)
                                .longitude(-50.81)
                                .googleTypes("cafe")
                                .category("cafe")
                                .build(),
                        "NOT_LOCAL",
                        "chain",
                        null);

        assertEquals(
                Boolean.FALSE,
                jdbcTemplate.queryForObject(
                        "SELECT is_local FROM registration.place WHERE id = ?",
                        Boolean.class,
                        saved.getId()));
        assertEquals(
                "NOT_LOCAL",
                jdbcTemplate.queryForObject(
                        "SELECT verdict FROM registration.place_curation WHERE place_id = ?",
                        String.class,
                        saved.getId()));
    }

    @Test
    @DisplayName("V1 Google persist writes a 30-day TTL on the migrated place table")
    void v1PersistStampsGoogleTtl() {
        placePersistService.saveIfAbsent(
                Place.builder()
                        .googlePlaceId("ChIJ-schema-ttl")
                        .name("Ttl Cafe")
                        .address("Rua Ttl")
                        .latitude(-29.36)
                        .longitude(-50.86)
                        .googleTypes("cafe")
                        .category("cafe")
                        .build());

        jdbcTemplate.query(
                "SELECT origin, google_synced_at, google_expires_at "
                        + "FROM registration.place WHERE google_place_id = 'ChIJ-schema-ttl'",
                rs -> {
                    assertTrue(rs.next());
                    assertEquals("GOOGLE", rs.getString("origin"));
                    assertNotNull(rs.getTimestamp("google_synced_at"));
                    assertNotNull(rs.getTimestamp("google_expires_at"));
                    assertTrue(
                            rs.getTimestamp("google_expires_at")
                                    .toLocalDateTime()
                                    .isAfter(LocalDateTime.now().plusDays(29)));
                    return null;
                });
        Integer count =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE google_place_id = 'ChIJ-schema-ttl'",
                        Integer.class);
        assertEquals(1, count);
    }

    private static Place published(
            String name, String category, boolean local, double latitude, double longitude) {
        return Place.builder()
                .name(name)
                .category(category)
                .address("Rua " + name)
                .latitude(latitude)
                .longitude(longitude)
                .origin(PlaceOrigin.OSM)
                .local(local)
                .visibility(PlaceVisibility.PUBLISHED)
                .build();
    }

    private String visibility(Long id) {
        return jdbcTemplate.queryForObject(
                "SELECT visibility FROM registration.place WHERE id = ?", String.class, id);
    }

    private LocalDateTime verifiedAt(String slug) {
        return jdbcTemplate.queryForObject(
                "SELECT coverage_verified_at FROM registration.destination WHERE slug = ?",
                LocalDateTime.class,
                slug);
    }

    private static int indexOf(List<Place> places, String name) {
        for (int index = 0; index < places.size(); index++) {
            if (name.equals(places.get(index).getName())) {
                return index;
            }
        }
        return -1;
    }
}
