package br.voy.infrastructure.repository.relational;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.domain.entity.NearbyPlaces;
import br.voy.domain.entity.OpenPlaceRecord;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceVisibility;
import br.voy.domain.ports.GooglePlacesPort;
import br.voy.domain.ports.TripadvisorPort;
import br.voy.domain.service.GoogleFallbackService;
import br.voy.domain.service.OpenDataIngestionService;
import br.voy.infrastructure.ingestion.OsmExtractAdapter;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class TripadvisorMappingIT {

    private static final String HMAC_SECRET = "voy-jwt-hmac-secret-test-32bytes";

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private OpenDataIngestionService openDataIngestionService;
    @Autowired private GoogleFallbackService googleFallbackService;

    @MockBean private GooglePlacesPort googlePlacesPort;
    @MockBean private TripadvisorPort tripadvisorPort;

    @BeforeEach
    void stubs() {
        when(tripadvisorPort.scoreOnly(any())).thenReturn(Optional.of(4.2));
    }

    @Test
    @DisplayName(
            "OSM ref fills mapping, curator can correct it, and unmapped fallback skips Tripadvisor")
    void mappingFillCorrectionAndUnmappedFallback() throws Exception {
        List<OpenPlaceRecord> nativeOsm =
                new OsmExtractAdapter("classpath:opendata/osm-overpass.json", "").readAll();
        openDataIngestionService.ingest(
                nativeOsm,
                br.voy.testsupport.GeoJsonPolygons.parse(
                        "{\"type\":\"Polygon\",\"coordinates\":[[[-51.05,-29.55],[-50.70,-29.55],[-50.70,-29.20],[-51.05,-29.20],[-51.05,-29.55]]]}"),
                3);

        Long placeId =
                jdbcTemplate.queryForObject(
                        "SELECT id FROM registration.place WHERE name = 'Lago Negro' AND origin = 'OSM'",
                        Long.class);
        assertEquals(
                "d111",
                jdbcTemplate.queryForObject(
                        "SELECT tripadvisor_location_id FROM registration.place_tripadvisor_mapping WHERE place_id = ?",
                        String.class,
                        placeId));

        Long curatorUser = insertCurator();
        mockMvc.perform(
                        put("/v1/curators/places/" + placeId + "/tripadvisor-mapping")
                                .header("X-User-Token", jwt(curatorUser))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"tripadvisorLocationId\":\"d999\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(
                        put("/v1/curators/places/" + placeId + "/tripadvisor-mapping")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"tripadvisorLocationId\":\"d000\"}"))
                .andExpect(status().isUnauthorized());
        Long stranger = insertUser();
        mockMvc.perform(
                        put("/v1/curators/places/" + placeId + "/tripadvisor-mapping")
                                .header("X-User-Token", jwt(stranger))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"tripadvisorLocationId\":\"d000\"}"))
                .andExpect(status().isForbidden());
        Long absorbed =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place (name, address, latitude, longitude, origin, visibility, merged_into_id) "
                                + "VALUES ('Mapped Absorbed', 'Rua', -29.378, -50.875, 'GOOGLE', 'PUBLISHED', ?) RETURNING id",
                        Long.class,
                        placeId);
        mockMvc.perform(
                        put("/v1/curators/places/" + absorbed + "/tripadvisor-mapping")
                                .header("X-User-Token", jwt(curatorUser))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"tripadvisorLocationId\":\"d-survivor\"}"))
                .andExpect(status().isOk());
        assertEquals(
                "d-survivor",
                jdbcTemplate.queryForObject(
                        "SELECT tripadvisor_location_id FROM registration.place_tripadvisor_mapping WHERE place_id = ?",
                        String.class,
                        placeId));
        mockMvc.perform(
                        put("/v1/curators/places/999999/tripadvisor-mapping")
                                .header("X-User-Token", jwt(curatorUser))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"tripadvisorLocationId\":\"d000\"}"))
                .andExpect(status().isNotFound());
        Long hiddenSurvivor =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place (name, address, latitude, longitude, origin, visibility) "
                                + "VALUES ('Hidden Mapped Survivor', 'Rua', -29.378, -50.875, 'OSM', 'PENDING_REVIEW') RETURNING id",
                        Long.class);
        Long hiddenAbsorbed =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place (name, address, latitude, longitude, origin, visibility, merged_into_id) "
                                + "VALUES ('Hidden Mapped Absorbed', 'Rua', -29.378, -50.875, 'GOOGLE', 'PUBLISHED', ?) RETURNING id",
                        Long.class,
                        hiddenSurvivor);
        mockMvc.perform(
                        put("/v1/curators/places/" + hiddenAbsorbed + "/tripadvisor-mapping")
                                .header("X-User-Token", jwt(curatorUser))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"tripadvisorLocationId\":\"d-hidden\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        put("/v1/curators/places/" + hiddenSurvivor + "/tripadvisor-mapping")
                                .header("X-User-Token", jwt(curatorUser))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"tripadvisorLocationId\":\"d-hidden\"}"))
                .andExpect(status().isNotFound());
        assertEquals(
                0,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place_tripadvisor_mapping WHERE tripadvisor_location_id = 'd-hidden'",
                        Integer.class));
        mockMvc.perform(
                        put("/v1/curators/places/" + placeId + "/tripadvisor-mapping")
                                .header("X-User-Token", jwt(curatorUser))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"tripadvisorLocationId\":\"\"}"))
                .andExpect(status().isUnprocessableEntity());
        openDataIngestionService.ingest(
                nativeOsm,
                br.voy.testsupport.GeoJsonPolygons.parse(
                        "{\"type\":\"Polygon\",\"coordinates\":[[[-51.05,-29.55],[-50.70,-29.55],[-50.70,-29.20],[-51.05,-29.20],[-51.05,-29.55]]]}"),
                3);
        assertEquals(
                "d-survivor",
                jdbcTemplate.queryForObject(
                        "SELECT tripadvisor_location_id FROM registration.place_tripadvisor_mapping WHERE place_id = ?",
                        String.class,
                        placeId));
        assertEquals(
                "CURATOR",
                jdbcTemplate.queryForObject(
                        "SELECT origin FROM registration.place_tripadvisor_mapping WHERE place_id = ?",
                        String.class,
                        placeId));
        assertEquals(
                "d-survivor",
                jdbcTemplate.queryForObject(
                        "SELECT tripadvisor_location_id FROM registration.place_tripadvisor_mapping WHERE place_id = ?",
                        String.class,
                        placeId));
        assertEquals(
                "CURATOR",
                jdbcTemplate.queryForObject(
                        "SELECT origin FROM registration.place_tripadvisor_mapping WHERE place_id = ?",
                        String.class,
                        placeId));

        jdbcTemplate.update(
                "UPDATE registration.destination SET coverage_verified_at = NOW() WHERE slug = 'gramado-canela'");
        when(googlePlacesPort.getNearbyPlacesWithoutPhotos(any(), anyInt(), any(), any()))
                .thenReturn(
                        new NearbyPlaces(
                                List.of(
                                        Place.builder()
                                                .name("Unmapped Google")
                                                .googlePlaceId("ChIJ-unmapped")
                                                .latitude(-29.378)
                                                .longitude(-50.876)
                                                .googleTypes("cafe")
                                                .category("cafe")
                                                .visibility(PlaceVisibility.PUBLISHED)
                                                .build()),
                                null));
        googleFallbackService.supplement(
                destination(), new br.voy.domain.entity.Coordinates(-29.378, -50.876), 1000, null);
        verify(tripadvisorPort, never()).scoreOnly(any());

        when(googlePlacesPort.getNearbyPlacesWithoutPhotos(any(), anyInt(), any(), any()))
                .thenReturn(
                        new NearbyPlaces(
                                List.of(
                                        Place.builder()
                                                .name("Lago Negro")
                                                .googlePlaceId("ChIJ-lago")
                                                .latitude(-29.378)
                                                .longitude(-50.876)
                                                .googleTypes("cafe")
                                                .category("cafe")
                                                .visibility(PlaceVisibility.PUBLISHED)
                                                .build()),
                                null));
        googleFallbackService.supplement(
                destination(), new br.voy.domain.entity.Coordinates(-29.378, -50.876), 1000, null);
        verify(tripadvisorPort).scoreOnly("d-survivor");
    }

    private br.voy.domain.entity.Destination destination() {
        Long id =
                jdbcTemplate.queryForObject(
                        "SELECT id FROM registration.destination WHERE slug = 'gramado-canela'",
                        Long.class);
        return br.voy.domain.entity.Destination.builder()
                .id(id)
                .dailyGoogleCalls(150)
                .peakMultiplier(new java.math.BigDecimal("2.5"))
                .coverageVerifiedAt(java.time.LocalDateTime.now())
                .build();
    }

    private Long insertCurator() {
        Long userId =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.\"user\" "
                                + "(name, surname, phone, date_birth, sex, marital_status, city, state, cpf, occupation) "
                                + "VALUES ('Cur', 'Silva', '54000000000111', TIMESTAMP '1990-01-01', 'MALE', 'SINGLE', 'City', 'RS', '10987654321', 'Guide') "
                                + "RETURNING id",
                        Long.class);
        jdbcTemplate.update(
                "INSERT INTO registration.user_role (user_id, role_id) "
                        + "SELECT ?, id FROM registration.role WHERE name = 'CURATOR'",
                userId);
        jdbcTemplate.update(
                "INSERT INTO registration.curator (user_id, active) VALUES (?, TRUE)", userId);
        return userId;
    }

    private Long insertUser() {
        return jdbcTemplate.queryForObject(
                "INSERT INTO registration.\"user\" "
                        + "(name, surname, phone, date_birth, sex, marital_status, city, state, cpf, occupation) "
                        + "VALUES ('No', 'Role', '54000000000112', TIMESTAMP '1990-01-01', 'MALE', 'SINGLE', 'City', 'RS', '10987654322', 'Guide') "
                        + "RETURNING id",
                Long.class);
    }

    private static String jwt(Long userId) throws Exception {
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
