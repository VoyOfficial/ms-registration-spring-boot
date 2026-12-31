package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;

import br.voy.domain.entity.NearbyPlaces;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceVisibility;
import br.voy.domain.ports.GooglePlacesPort;
import br.voy.domain.ports.TripadvisorPort;
import br.voy.domain.service.CoverageReportService;
import br.voy.domain.service.OpenDataIngestionService;
import br.voy.infrastructure.job.CadasturSyncJob;
import br.voy.infrastructure.job.GoogleRevalidationJob;
import br.voy.infrastructure.job.LocalScoreRecomputeJob;
import br.voy.infrastructure.job.OpenDataSyncJob;
import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

abstract class NearbyV2HttpPostgresFixture {

    protected static final String HMAC_SECRET = "voy-jwt-hmac-secret-test-32bytes";

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @Autowired protected MockMvc mockMvc;
    @Autowired protected JdbcTemplate jdbcTemplate;
    @Autowired protected OpenDataSyncJob openDataSyncJob;
    @Autowired protected CadasturSyncJob cadasturSyncJob;
    @Autowired protected LocalScoreRecomputeJob localScoreRecomputeJob;
    @Autowired protected CoverageReportService coverageReportService;
    @Autowired protected OpenDataIngestionService openDataIngestionService;
    @Autowired protected GoogleRevalidationJob googleRevalidationJob;

    @MockBean protected GooglePlacesPort googlePlacesPort;
    @MockBean protected TripadvisorPort tripadvisorPort;

    @org.junit.jupiter.api.BeforeEach
    void stubGoogle() {
        when(googlePlacesPort.getNearbyPlaces(any(), anyInt(), any(), any()))
                .thenReturn(new NearbyPlaces(List.of(), null));
        when(googlePlacesPort.getNearbyPlacesWithoutPhotos(any(), anyInt(), any(), any()))
                .thenReturn(new NearbyPlaces(List.of(), null));
        org.mockito.Mockito.clearInvocations(tripadvisorPort);
    }

    protected void geocodeOwnBaseRowWithoutGoogleId() {
        Long id =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place (name, address, city, latitude, longitude, origin, visibility, destination_id) "
                                + "VALUES ('Pousada Sem Coord', 'Rua', 'Gramado', 0, 0, 'CADASTUR', 'PUBLISHED', "
                                + "(SELECT id FROM registration.destination WHERE slug = 'gramado-canela')) RETURNING id",
                        Long.class);
        int before =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place", Integer.class);
        when(googlePlacesPort.getPlaceFromText("Pousada Sem Coord", "Gramado"))
                .thenReturn(
                        br.voy.domain.entity.PlaceDetails.builder()
                                .latitude(-29.379)
                                .longitude(-50.876)
                                .build());
        googleRevalidationJob.run();
        assertEquals(
                before,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place", Integer.class));
        assertEquals(
                -29.379,
                jdbcTemplate.queryForObject(
                        "SELECT latitude FROM registration.place WHERE id = ?", Double.class, id));
        assertEquals(
                "CADASTUR",
                jdbcTemplate.queryForObject(
                        "SELECT origin FROM registration.place WHERE id = ?", String.class, id));
        assertEquals(
                null,
                jdbcTemplate.queryForObject(
                        "SELECT google_place_id FROM registration.place WHERE id = ?",
                        String.class,
                        id));
    }

    protected void stampCoverage() {
        jdbcTemplate.update(
                "UPDATE registration.destination SET coverage_verified_at = NOW() WHERE slug = 'gramado-canela'");
    }

    protected void stubGooglePlace(String name, String googlePlaceId, double lat, double lon) {
        NearbyPlaces googlePage =
                new NearbyPlaces(
                        List.of(
                                Place.builder()
                                        .name(name)
                                        .googlePlaceId(googlePlaceId)
                                        .latitude(lat)
                                        .longitude(lon)
                                        .visibility(PlaceVisibility.PUBLISHED)
                                        .build()),
                        null);
        when(googlePlacesPort.getNearbyPlaces(any(), anyInt(), any(), any()))
                .thenReturn(googlePage);
        when(googlePlacesPort.getNearbyPlacesWithoutPhotos(any(), anyInt(), any(), any()))
                .thenReturn(googlePage);
    }

    protected long insertPlace(
            String name, double lat, double lon, boolean local, boolean observation, Double score) {
        return jdbcTemplate.queryForObject(
                "INSERT INTO registration.place "
                        + "(name, address, latitude, longitude, origin, is_local, em_observacao, visibility, local_score, destination_id) "
                        + "VALUES (?, 'Rua', ?, ?, 'OSM', ?, ?, 'PUBLISHED', ?, "
                        + "(SELECT id FROM registration.destination WHERE slug = 'gramado-canela')) RETURNING id",
                Long.class,
                name,
                lat,
                lon,
                local,
                observation,
                score);
    }

    protected Long insertAdmin() {
        return insertAdminUser("Admin", "54000000000992", "10987654322");
    }

    protected Long insertAdminUser(String name, String phone, String cpf) {
        Long userId = insertUser(name, phone, cpf);
        jdbcTemplate.update(
                "INSERT INTO registration.user_role (user_id, role_id) "
                        + "SELECT ?, id FROM registration.role WHERE name = 'ADMIN'",
                userId);
        return userId;
    }

    protected Long insertActiveCurator(String name, String phone, String cpf) {
        Long userId = insertUser(name, phone, cpf);
        jdbcTemplate.update(
                "INSERT INTO registration.user_role (user_id, role_id) "
                        + "SELECT ?, id FROM registration.role WHERE name = 'CURATOR'",
                userId);
        jdbcTemplate.update(
                "INSERT INTO registration.curator (user_id, active) VALUES (?, TRUE)", userId);
        return userId;
    }

    protected Long insertPendingDedupCandidate(String leftName, String rightName) {
        long a = insertPlace(leftName, -29.40, -50.90, false, false, null);
        long b = insertPlace(rightName, -29.40, -50.90, false, false, null);
        long low = Math.min(a, b);
        long high = Math.max(a, b);
        return jdbcTemplate.queryForObject(
                "INSERT INTO registration.place_dedup_candidate "
                        + "(place_a_id, place_b_id, place_low_id, place_high_id, score, state) "
                        + "VALUES (?, ?, ?, ?, 0.70, 'PENDING_REVIEW') RETURNING id",
                Long.class,
                a,
                b,
                low,
                high);
    }

    protected Long insertUser(String name, String phone, String cpf) {
        return jdbcTemplate.queryForObject(
                "INSERT INTO registration.\"user\" "
                        + "(name, surname, phone, date_birth, sex, marital_status, city, state, cpf, occupation) "
                        + "VALUES (?, 'Silva', ?, TIMESTAMP '1990-01-01', 'MALE', 'SINGLE', 'City', 'RS', ?, 'Guide') "
                        + "RETURNING id",
                Long.class,
                name,
                phone,
                cpf);
    }

    protected static String jwt(Long userId) throws Exception {
        SignedJWT signed =
                new SignedJWT(
                        new JWSHeader(JWSAlgorithm.HS256),
                        new JWTClaimsSet.Builder()
                                .claim("userId", userId)
                                .issuer("voy-ms-registration")
                                .audience("voy-app")
                                .issueTime(Date.from(Instant.now().minusSeconds(60)))
                                .expirationTime(Date.from(Instant.now().plusSeconds(3600)))
                                .build());
        signed.sign(new MACSigner(HMAC_SECRET.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        return signed.serialize();
    }
}
