package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlacePhoto;
import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
class PlacePersistServicePhotoHealPostgresTest {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @Autowired private PlacePersistService placePersistService;
    @Autowired private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("saveIfAbsent stores list photos on an existing row without a banner")
    void saveIfAbsentHealsExistingRowWithoutBanner() {
        Long id =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place (name, google_place_id, address, latitude, longitude, origin, visibility, principal_photo) "
                                + "VALUES ('Heal Seed', 'ChIJ-heal-1', 'Rua', -29.37, -50.87, 'GOOGLE', 'PUBLISHED', '') RETURNING id",
                        Long.class);
        placePersistService.saveIfAbsent(
                Place.builder()
                        .name("Heal Seed")
                        .googlePlaceId("ChIJ-heal-1")
                        .principalPhoto("heal-ref")
                        .photos(
                                List.of(
                                        PlacePhoto.builder()
                                                .photoReference("heal-ref")
                                                .imageBase64("AQID")
                                                .build()))
                        .latitude(-29.37)
                        .longitude(-50.87)
                        .build());
        assertEquals(
                "heal-ref",
                jdbcTemplate.queryForObject(
                        "SELECT principal_photo FROM registration.place WHERE id = ?",
                        String.class,
                        id));
        assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place_photos WHERE place_id = ?",
                        Integer.class,
                        id));
        assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE google_place_id = 'ChIJ-heal-1'",
                        Integer.class));
        placePersistService.saveIfAbsent(
                Place.builder()
                        .name("Heal Seed")
                        .googlePlaceId("ChIJ-heal-1")
                        .principalPhoto("heal-ref")
                        .photos(
                                List.of(
                                        PlacePhoto.builder()
                                                .photoReference("heal-ref")
                                                .imageBase64("AQID")
                                                .build()))
                        .build());
        assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place_photos WHERE place_id = ?",
                        Integer.class,
                        id));
    }

    @Test
    @DisplayName("Incoming without photo bytes does not store a photo")
    void incomingWithoutBytesDoesNotStorePhoto() {
        Long id =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place (name, google_place_id, address, latitude, longitude, origin, visibility, principal_photo) "
                                + "VALUES ('Heal Empty', 'ChIJ-heal-2', 'Rua', -29.37, -50.87, 'GOOGLE', 'PUBLISHED', '') RETURNING id",
                        Long.class);
        placePersistService.saveIfAbsent(
                Place.builder()
                        .name("Heal Empty")
                        .googlePlaceId("ChIJ-heal-2")
                        .principalPhoto("empty-ref")
                        .photos(List.of())
                        .build());
        assertEquals(
                0,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place_photos WHERE place_id = ?",
                        Integer.class,
                        id));
        assertTrue(
                jdbcTemplate
                        .queryForObject(
                                "SELECT principal_photo FROM registration.place WHERE id = ?",
                                String.class,
                                id)
                        .isBlank());
    }
}
