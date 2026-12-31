package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceOrigin;
import br.voy.domain.entity.PlaceSource;
import br.voy.domain.entity.PlaceSourceLink;
import br.voy.domain.entity.PlaceVisibility;
import br.voy.domain.entity.TouristHotspot;
import br.voy.domain.repository.PlaceSourceLinkRepository;
import br.voy.domain.repository.TouristHotspotRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class LocalFirstRankerTest {

    @Test
    @DisplayName("Ranking a discover candidate set loads links once in batch")
    void viewsLoadsLinksOnceForTheCandidateSet() {
        CountingLinkRepository links = new CountingLinkRepository();
        CountingHotspotRepository hotspots = new CountingHotspotRepository();
        LocalScoreCalculator calculator = new LocalScoreCalculator();
        LocalFirstRanker ranker =
                new LocalFirstRanker(
                        new VisitPlacePolicy(),
                        new OwnBaseProvenance(),
                        new LocalPlaceSignals(calculator),
                        calculator,
                        links,
                        hotspots);
        List<Place> candidates = new ArrayList<>();
        for (int index = 1; index <= 5; index++) {
            candidates.add(
                    Place.builder()
                            .id((long) index)
                            .name("Cafe " + index)
                            .origin(PlaceOrigin.GOOGLE)
                            .category("cafe")
                            .googleTypes("cafe")
                            .visibility(PlaceVisibility.PUBLISHED)
                            .latitude(-29.37)
                            .longitude(-50.87)
                            .build());
        }
        links.rows.add(
                PlaceSourceLink.builder()
                        .placeId(1L)
                        .source(PlaceSource.OSM)
                        .externalId("node/1")
                        .build());

        List<Place> ranked = ranker.views(candidates, null, 9L);

        assertEquals(1, links.batchCalls.get());
        assertEquals(0, links.singleCalls.get());
        assertEquals(1, hotspots.byDestinationCalls.get());
        assertEquals(0, hotspots.findAllCalls.get());
        assertTrue(ranked.get(0).isOwnBase());
    }

    private static final class CountingLinkRepository implements PlaceSourceLinkRepository {
        private final AtomicInteger batchCalls = new AtomicInteger();
        private final AtomicInteger singleCalls = new AtomicInteger();
        private final List<PlaceSourceLink> rows = new ArrayList<>();

        @Override
        public PlaceSourceLink save(PlaceSourceLink link) {
            return link;
        }

        @Override
        public Optional<PlaceSourceLink> findBySourceAndExternalId(
                PlaceSource source, String externalId) {
            return Optional.empty();
        }

        @Override
        public List<PlaceSourceLink> findByPlaceId(Long placeId) {
            singleCalls.incrementAndGet();
            return List.of();
        }

        @Override
        public List<PlaceSourceLink> findByPlaceIds(List<Long> placeIds) {
            batchCalls.incrementAndGet();
            return rows;
        }
    }

    private static final class CountingHotspotRepository implements TouristHotspotRepository {
        private final AtomicInteger findAllCalls = new AtomicInteger();
        private final AtomicInteger byDestinationCalls = new AtomicInteger();

        @Override
        public List<TouristHotspot> findAll() {
            findAllCalls.incrementAndGet();
            return List.of();
        }

        @Override
        public List<TouristHotspot> findByDestinationId(Long destinationId) {
            byDestinationCalls.incrementAndGet();
            return List.of();
        }

        @Override
        public TouristHotspot save(TouristHotspot hotspot) {
            return hotspot;
        }

        @Override
        public void deleteOsmDerivedByDestinationId(Long destinationId) {}
    }
}
