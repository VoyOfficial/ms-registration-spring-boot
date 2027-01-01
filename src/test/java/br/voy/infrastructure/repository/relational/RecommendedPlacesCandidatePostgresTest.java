package br.voy.infrastructure.repository.relational;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.domain.entity.Place;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.utils.BoundingBox;
import br.voy.domain.utils.GeoCalculator;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
class RecommendedPlacesCandidatePostgresTest {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @Autowired private PlaceRepository placeRepository;
    @Autowired private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName(
            "Active recommendation query skips organic Sao Paulo rows and does not load place_photos")
    void candidateQuerySkipsOrganicAndDoesNotLoadPhotos() {
        Long organicId =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place "
                                + "(name, address, city, state, latitude, longitude, status, origin, visibility, google_place_id) "
                                + "VALUES ('SP Organic Candidate', 'Rua', 'Sao Paulo', 'SP', -23.5614, -46.6559, FALSE, 'GOOGLE', 'PUBLISHED', 'ChIJSpOrganicCand90') "
                                + "RETURNING id",
                        Long.class);
        jdbcTemplate.update(
                "INSERT INTO registration.place_photos (place_id, photo_reference, image_base64, height, width) "
                        + "VALUES (?, 'cand-org', decode('YWJj', 'base64'), 10, 10)",
                organicId);
        Long windowlessId =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place "
                                + "(name, address, city, state, latitude, longitude, status, origin, visibility, google_place_id) "
                                + "VALUES ('SP Windowless Candidate', 'Rua', 'Sao Paulo', 'SP', -23.5614, -46.6559, TRUE, 'GOOGLE', 'PUBLISHED', 'ChIJSpWindowlessCand90') "
                                + "RETURNING id",
                        Long.class);
        jdbcTemplate.update(
                "INSERT INTO registration.place_photos (place_id, photo_reference, image_base64, height, width) "
                        + "VALUES (?, 'cand-windowless', decode('YWJj', 'base64'), 10, 10)",
                windowlessId);
        Long sponsorId =
                jdbcTemplate.queryForObject(
                        "SELECT id FROM registration.place WHERE google_place_id = 'ChIJsdUuyRc1GZURg7Hy1kfaAeU'",
                        Long.class);
        jdbcTemplate.update("DELETE FROM registration.place_photos WHERE place_id = ?", sponsorId);
        jdbcTemplate.update(
                "INSERT INTO registration.place_photos (place_id, photo_reference, image_base64, height, width) "
                        + "VALUES (?, 'cand-sponsor', decode('YWJj', 'base64'), 10, 10)",
                sponsorId);

        BoundingBox saoPaulo = GeoCalculator.boundingBox(-23.5614, -46.6559, 50d, 6371d);
        List<Place> saoPauloCandidates =
                placeRepository.findActiveRecommendedPlacesWithinBoundingBox(
                        saoPaulo, LocalDate.now());
        assertTrue(saoPauloCandidates.stream().noneMatch(place -> organicId.equals(place.getId())));
        assertTrue(
                saoPauloCandidates.stream().noneMatch(place -> windowlessId.equals(place.getId())));

        BoundingBox gramado = GeoCalculator.boundingBox(-29.37855, -50.8744, 50d, 6371d);
        List<Place> gramadoCandidates =
                placeRepository.findActiveRecommendedPlacesWithinBoundingBox(
                        gramado, LocalDate.now());
        Place sponsor =
                gramadoCandidates.stream()
                        .filter(place -> sponsorId.equals(place.getId()))
                        .findFirst()
                        .orElseThrow();
        assertTrue(sponsor.getPhotos() == null || sponsor.getPhotos().isEmpty());

        List<Place> hydrated = placeRepository.findPlacesByIds(List.of(sponsorId));
        assertFalse(hydrated.isEmpty());
        assertFalse(hydrated.get(0).getPhotos() == null || hydrated.get(0).getPhotos().isEmpty());
    }
}
