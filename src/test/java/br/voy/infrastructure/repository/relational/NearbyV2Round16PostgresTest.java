package br.voy.infrastructure.repository.relational;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceOrigin;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.service.PlacePersistService;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
class NearbyV2Round16PostgresTest {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @Autowired private PlaceRepository placeRepository;
    @Autowired private PlacePersistService placePersistService;
    @Autowired private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("Own-base candidates ignore name and keep every published row in the 50 m box")
    void ownBaseCandidatesDoNotFilterByName() {
        jdbcTemplate.update(
                "INSERT INTO registration.place (name, address, latitude, longitude, origin, visibility) "
                        + "VALUES ('Cafe Um', 'Rua', -29.377, -50.877, 'OSM', 'PUBLISHED')");
        jdbcTemplate.update(
                "INSERT INTO registration.place (name, address, latitude, longitude, origin, visibility) "
                        + "VALUES ('Padaria Dois', 'Rua', -29.377, -50.877, 'FSQ_OS', 'PUBLISHED')");
        List<Place> candidates = placeRepository.findOwnBaseCandidates(-29.377, -50.877, 50);
        assertEquals(2, candidates.size());
        assertTrue(candidates.stream().anyMatch(place -> "Cafe Um".equals(place.getName())));
        assertTrue(candidates.stream().anyMatch(place -> "Padaria Dois".equals(place.getName())));
    }

    @Test
    @DisplayName("Non-Latin names match on the migrated schema after the Unicode fold")
    void nonLatinNamesMatchOnMigratedSchema() {
        Long osmId =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place (name, address, latitude, longitude, origin, visibility) "
                                + "VALUES ('東京', 'Rua', -29.379, -50.879, 'OSM', 'PUBLISHED') RETURNING id",
                        Long.class);
        jdbcTemplate.update(
                "INSERT INTO registration.place (name, address, latitude, longitude, origin, visibility) "
                        + "VALUES ('大阪', 'Rua', -29.379, -50.879, 'OSM', 'PUBLISHED')");
        Place matched =
                placePersistService
                        .findExisting(
                                Place.builder()
                                        .name("東京")
                                        .googlePlaceId("ChIJ-tokyo")
                                        .latitude(-29.379)
                                        .longitude(-50.879)
                                        .origin(PlaceOrigin.GOOGLE)
                                        .build())
                        .orElseThrow();
        assertEquals(osmId, matched.getId());
        assertTrue(
                placePersistService
                        .findExisting(
                                Place.builder()
                                        .name("京都")
                                        .googlePlaceId("ChIJ-kyoto")
                                        .latitude(-29.379)
                                        .longitude(-50.879)
                                        .origin(PlaceOrigin.GOOGLE)
                                        .build())
                        .isEmpty());
    }
}
