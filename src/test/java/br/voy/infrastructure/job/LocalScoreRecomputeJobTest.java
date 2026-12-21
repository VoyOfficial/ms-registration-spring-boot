package br.voy.infrastructure.job;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceVisibility;
import br.voy.domain.service.LocalScoreCalculator;
import br.voy.testsupport.MapPlaceRepository;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class LocalScoreRecomputeJobTest {

    @Test
    @DisplayName("The recompute job persists a score only when a non-Google signal exists")
    void runPersistsLocalScores() {
        Map<Long, Place> places = new LinkedHashMap<>();
        places.put(
                1L,
                Place.builder()
                        .id(1L)
                        .name("Local")
                        .local(true)
                        .category("cafe")
                        .visibility(PlaceVisibility.PUBLISHED)
                        .rating(4.9f)
                        .build());
        places.put(
                2L,
                Place.builder()
                        .id(2L)
                        .name("Google only")
                        .local(false)
                        .chain(true)
                        .visibility(PlaceVisibility.PUBLISHED)
                        .rating(4.9f)
                        .build());
        MapPlaceRepository repository = new MapPlaceRepository(places);

        int updated =
                new LocalScoreRecomputeJob(
                                new LocalScoreCalculator(),
                                repository,
                                new br.voy.domain.repository.TouristHotspotRepository() {
                                    @Override
                                    public java.util.List<br.voy.domain.entity.TouristHotspot>
                                            findAll() {
                                        return java.util.List.of();
                                    }

                                    @Override
                                    public br.voy.domain.entity.TouristHotspot save(
                                            br.voy.domain.entity.TouristHotspot hotspot) {
                                        return hotspot;
                                    }

                                    @Override
                                    public void deleteOsmDerivedByDestinationId(
                                            Long destinationId) {}
                                })
                        .run();

        assertEquals(1, updated);
        assertTrue(places.get(1L).getLocalScore().doubleValue() > 0);
        assertTrue(places.get(1L).getLocalScoreSignals().contains("\"localShare\":0"));
        assertTrue(places.get(1L).getLocalScoreSignals().contains("\"hidden\":1"));
        assertTrue(places.get(1L).getLocalScoreSignals().contains("\"value\":1"));
        assertTrue(places.get(1L).getLocalScoreSignals().contains("\"saves\":0"));
        assertNull(places.get(2L).getLocalScore());
    }
}
