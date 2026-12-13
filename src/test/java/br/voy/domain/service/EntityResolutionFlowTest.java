package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import br.voy.domain.entity.DedupBand;
import br.voy.domain.entity.DedupCandidate;
import br.voy.domain.entity.DedupState;
import br.voy.domain.entity.OpenPlaceRecord;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceOrigin;
import br.voy.domain.entity.PlaceSource;
import br.voy.domain.entity.PlaceSourceLink;
import br.voy.domain.entity.PlaceVisibility;
import br.voy.domain.repository.DedupCandidateRepository;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.repository.PlaceSourceLinkRepository;
import br.voy.infrastructure.job.EntityResolutionJob;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class EntityResolutionFlowTest {

    @Test
    @DisplayName("The dedup job merges, hides, or keeps places according to the score band")
    void jobPersistsEveryBand() {
        PlaceStore store = pair(1L, "padaria central", "bakery", 2L, "padaria central", "bakery");
        EntityResolutionService resolution = resolution(store);

        new EntityResolutionJob(resolution).run();

        assertEquals(1L, store.get(2L).getMergedIntoId());
        assertEquals(DedupState.MERGED, store.candidate(1L, 2L).getState());
    }

    @Test
    @DisplayName("A mid-range score hides only the newer place")
    void jobHidesTheIncomingPlace() {
        PlaceStore store = pair(3L, "abcdef", "shop", 4L, "abxxef", "shop");
        EntityResolutionService resolution = resolution(store);
        assertEquals(
                DedupBand.PENDING_REVIEW,
                resolution.decide(resolution.score(store.get(3L), store.get(4L))));

        new EntityResolutionJob(resolution).run();

        assertEquals(PlaceVisibility.PENDING_REVIEW, store.get(4L).getVisibility());
        assertEquals(PlaceVisibility.PUBLISHED, store.get(3L).getVisibility());
        assertNull(store.get(3L).getMergedIntoId());
        assertEquals(DedupState.PENDING_REVIEW, store.candidate(3L, 4L).getState());
    }

    @Test
    @DisplayName("A low score leaves both places published")
    void jobKeepsALowScorePairSeparate() {
        PlaceStore store = new PlaceStore();
        store.save(place(5L, "aaaa", "cafe", -29.37, -50.87));
        store.save(place(6L, "bbbb", "lodging", -29.37, -50.87));
        EntityResolutionService resolution = resolution(store);
        assertEquals(
                DedupBand.SEPARATE,
                resolution.decide(resolution.score(store.get(5L), store.get(6L))));

        new EntityResolutionJob(resolution).run();

        assertEquals(PlaceVisibility.PUBLISHED, store.get(5L).getVisibility());
        assertEquals(PlaceVisibility.PUBLISHED, store.get(6L).getVisibility());
        assertNull(store.get(5L).getMergedIntoId());
        assertEquals(DedupState.KEPT_SEPARATE, store.candidate(5L, 6L).getState());
    }

    @Test
    @DisplayName(
            "Ingesting a duplicate open-data row merges it instead of publishing a second place")
    void ingestMergesAHighScoreDuplicate() {
        PlaceStore store = new PlaceStore();
        EntityResolutionService resolution =
                new EntityResolutionService(
                        store, store.links(), store.candidates(), 0.85, 0.65, 0.5, 0.35, 0.15);
        OpenDataIngestionService ingestion =
                new OpenDataIngestionService(store, store.links(), null, List.of(), resolution);
        OpenPlaceRecord first =
                OpenPlaceRecord.builder()
                        .externalId("node/1")
                        .name("padaria central")
                        .latitude(-29.37)
                        .longitude(-50.87)
                        .category("bakery")
                        .source(PlaceSource.OSM)
                        .build();
        OpenPlaceRecord second =
                first.toBuilder().externalId("fsq-1").source(PlaceSource.FSQ_OS).build();

        ingestion.ingest(List.of(first, second), null, 0);

        Place absorbed =
                store.all().stream()
                        .filter(place -> place.getMergedIntoId() != null)
                        .findFirst()
                        .orElseThrow();
        assertEquals(DedupState.MERGED, store.onlyCandidate().getState());
        assertEquals(PlaceOrigin.OSM, store.get(absorbed.getMergedIntoId()).getOrigin());
        assertEquals(2, store.linkCount());
    }

    private static EntityResolutionService resolution(PlaceStore store) {
        return new EntityResolutionService(
                store, store.links(), store.candidates(), 0.85, 0.65, 0.5, 0.35, 0.15);
    }

    private static PlaceStore pair(
            long leftId,
            String leftName,
            String leftCategory,
            long rightId,
            String rightName,
            String rightCategory) {
        PlaceStore store = new PlaceStore();
        store.save(place(leftId, leftName, leftCategory, -29.37, -50.87));
        store.save(place(rightId, rightName, rightCategory, -29.37, -50.87));
        return store;
    }

    private static Place place(
            long id, String name, String category, double latitude, double longitude) {
        return Place.builder()
                .id(id)
                .name(name)
                .category(category)
                .latitude(latitude)
                .longitude(longitude)
                .visibility(PlaceVisibility.PUBLISHED)
                .origin(PlaceOrigin.OSM)
                .build();
    }

    private static final class PlaceStore
            implements PlaceRepository, PlaceSourceLinkRepository, DedupCandidateRepository {
        private final Map<Long, Place> places = new LinkedHashMap<>();
        private final LinkStore links = new LinkStore();
        private final Map<String, DedupCandidate> candidates = new HashMap<>();
        private final AtomicLong sequence = new AtomicLong(100);

        private Place get(long id) {
            return places.get(id);
        }

        private List<Place> all() {
            return new ArrayList<>(places.values());
        }

        private DedupCandidate onlyCandidate() {
            return candidates.values().iterator().next();
        }

        private int linkCount() {
            return links.findByPlaceIds(List.of()).size();
        }

        private DedupCandidate candidate(long left, long right) {
            long low = Math.min(left, right);
            long high = Math.max(left, right);
            return candidates.get(low + ":" + high);
        }

        private PlaceSourceLinkRepository links() {
            return links;
        }

        private DedupCandidateRepository candidates() {
            return this;
        }

        private Place save(Place place) {
            long id = place.getId() == null ? sequence.incrementAndGet() : place.getId();
            Place stored = place.toBuilder().id(id).build();
            places.put(id, stored);
            return stored;
        }

        @Override
        public Place savePlace(Place placeDomain) {
            return save(placeDomain);
        }

        @Override
        public Optional<Place> findPlaceById(Long placeId) {
            return Optional.ofNullable(places.get(placeId));
        }

        @Override
        public List<Place> findResolvablePlaces() {
            List<Place> resolvable = new ArrayList<>();
            for (Place place : places.values()) {
                if (place.getMergedIntoId() == null
                        && place.getVisibility() != PlaceVisibility.PENDING_REVIEW) {
                    resolvable.add(place);
                }
            }
            return resolvable;
        }

        @Override
        public List<Place> findExpiredGooglePlaces(LocalDateTime now) {
            return List.of();
        }

        @Override
        public List<Place> findByLocalScoreGreaterThan(java.math.BigDecimal minScore) {
            return List.of();
        }

        @Override
        public br.voy.domain.entity.PlacePhoto savePlacePhoto(
                Long placeId, br.voy.domain.entity.PlacePhoto placePhoto) {
            return placePhoto;
        }

        @Override
        public List<br.voy.domain.entity.PlacePhoto> saveAllPlacePhoto(
                Long placeId, List<br.voy.domain.entity.PlacePhoto> placePhoto) {
            return List.of();
        }

        @Override
        public List<Place> findPlacesByIds(List<Long> placeIds) {
            return List.of();
        }

        @Override
        public Optional<br.voy.domain.entity.PlacePhoto> findPlacePhotoById(Long photoId) {
            return Optional.empty();
        }

        @Override
        public Optional<List<br.voy.domain.entity.PlacePhoto>> findAllPlacePhotoById(Long placeId) {
            return Optional.empty();
        }

        @Override
        public Optional<List<Place>> findPlaceByCity(String city) {
            return Optional.empty();
        }

        @Override
        public Optional<Place> findPlaceByGooglePlaceId(String googlePlaceId) {
            return Optional.empty();
        }

        @Override
        public List<Place> findPlacesByGooglePlaceIds(List<String> googlePlaceIds) {
            return List.of();
        }

        @Override
        public Optional<List<Place>> findPlacesWithinBoundingBox(
                br.voy.domain.utils.BoundingBox boundingBox) {
            return Optional.empty();
        }

        @Override
        public List<Place> findNearbyPlacesByCoordinates(
                double latitude, double longitude, int radiusInMeters) {
            return List.of();
        }

        @Override
        public List<Place> findPlacesByNameContaining(String placeName) {
            return List.of();
        }

        @Override
        public List<Place> findPlacesWithMissingCoordinates() {
            return List.of();
        }

        @Override
        public PlaceSourceLink save(PlaceSourceLink link) {
            return links.save(link);
        }

        @Override
        public Optional<PlaceSourceLink> findBySourceAndExternalId(
                PlaceSource source, String externalId) {
            return links.findBySourceAndExternalId(source, externalId);
        }

        @Override
        public List<PlaceSourceLink> findByPlaceId(Long placeId) {
            return links.findByPlaceId(placeId);
        }

        @Override
        public List<PlaceSourceLink> findByPlaceIds(List<Long> placeIds) {
            return links.findByPlaceIds(placeIds);
        }

        @Override
        public DedupCandidate save(DedupCandidate candidate) {
            candidates.put(candidate.getPlaceLowId() + ":" + candidate.getPlaceHighId(), candidate);
            return candidate;
        }

        @Override
        public Optional<DedupCandidate> findById(Long id) {
            return Optional.empty();
        }

        @Override
        public Optional<DedupCandidate> findByPair(long placeLowId, long placeHighId) {
            return Optional.ofNullable(candidates.get(placeLowId + ":" + placeHighId));
        }
    }

    private static final class LinkStore implements PlaceSourceLinkRepository {
        private final Map<String, PlaceSourceLink> links = new HashMap<>();

        @Override
        public PlaceSourceLink save(PlaceSourceLink link) {
            links.put(link.getSource() + ":" + link.getExternalId(), link);
            return link;
        }

        @Override
        public Optional<PlaceSourceLink> findBySourceAndExternalId(
                PlaceSource source, String externalId) {
            return Optional.ofNullable(links.get(source + ":" + externalId));
        }

        @Override
        public List<PlaceSourceLink> findByPlaceId(Long placeId) {
            List<PlaceSourceLink> found = new ArrayList<>();
            for (PlaceSourceLink link : links.values()) {
                if (placeId.equals(link.getPlaceId())) {
                    found.add(link);
                }
            }
            return found;
        }

        @Override
        public List<PlaceSourceLink> findByPlaceIds(List<Long> placeIds) {
            return new ArrayList<>(links.values());
        }
    }
}
