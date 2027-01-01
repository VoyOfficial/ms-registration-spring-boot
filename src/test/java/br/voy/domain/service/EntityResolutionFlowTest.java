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
import br.voy.domain.repository.PlaceSourceLinkRepository;
import br.voy.infrastructure.job.EntityResolutionJob;
import br.voy.testsupport.MapPlaceRepository;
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
    @DisplayName("A batch review never unpublishes a place that is already published")
    void batchReviewKeepsPublishedPlaces() {
        PlaceStore store = pair(3L, "abcdef", "shop", 4L, "abxxef", "shop");
        EntityResolutionService resolution = resolution(store);
        assertEquals(
                DedupBand.PENDING_REVIEW,
                resolution.decide(resolution.score(store.get(3L), store.get(4L))));

        new EntityResolutionJob(resolution).run();

        assertEquals(PlaceVisibility.PUBLISHED, store.get(3L).getVisibility());
        assertEquals(PlaceVisibility.PUBLISHED, store.get(4L).getVisibility());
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
                new OpenDataIngestionService(
                        store, store.links(), null, List.of(), resolution, null);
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

    @Test
    @DisplayName("The job merges a cross-language pair that shares street and door number")
    void jobMergesCrossLanguageSameAddress() {
        PlaceStore store = new PlaceStore();
        store.save(
                addressPlace(
                        11L, "fonte local", "Av. Borges de Medeiros, 2659", "tourist_attraction"));
        store.save(
                addressPlace(
                        12L,
                        "eternal love spring",
                        "Avenida Borges de Medeiros, 2659",
                        "tourist_attraction"));
        EntityResolutionService resolution = resolution(store);

        new EntityResolutionJob(resolution).run();

        assertEquals(11L, store.get(12L).getMergedIntoId());
        assertEquals(DedupState.MERGED, store.candidate(11L, 12L).getState());
    }

    @Test
    @DisplayName("Incoming address merge wins even when another neighbor has a closer name")
    void resolveIncomingMergesAddressPairDespiteCloserNameNeighbor() {
        PlaceStore store = new PlaceStore();
        store.save(addressPlace(21L, "fonte local", "Rua das Flores, 100", "tourist_attraction"));
        store.save(addressPlace(22L, "fonte loca", "Rua das Pedras, 200", "tourist_attraction"));
        Place incoming =
                addressPlace(
                        23L, "eternal love spring", "Rua das Flores, 100", "tourist_attraction");
        store.save(incoming);
        EntityResolutionService resolution = resolution(store);

        resolution.resolveIncoming(incoming);

        assertEquals(21L, store.get(23L).getMergedIntoId());
        assertEquals(DedupState.MERGED, store.candidate(21L, 23L).getState());
        assertEquals(null, store.get(22L).getMergedIntoId());
    }

    @Test
    @DisplayName("Incoming survivor of an address merge does not pair with another neighbor")
    void resolveIncomingStopsWhenIncomingSurvivesAddressMerge() {
        PlaceStore store = new PlaceStore();
        Place incoming =
                addressPlace(
                        21L, "eternal love spring", "Rua das Flores, 100", "tourist_attraction");
        store.save(incoming);
        store.save(addressPlace(22L, "fonte local", "Rua das Flores, 100", "tourist_attraction"));
        store.save(addressPlace(23L, "eternal love", "Rua das Pedras, 200", "tourist_attraction"));
        EntityResolutionService resolution = resolution(store);

        resolution.resolveIncoming(incoming);

        assertEquals(21L, store.get(22L).getMergedIntoId());
        assertEquals(null, store.get(21L).getMergedIntoId());
        assertEquals(null, store.get(23L).getMergedIntoId());
        assertEquals(null, store.candidate(21L, 23L));
    }

    @Test
    @DisplayName("Automatic KEPT_SEPARATE is re-evaluated and can merge")
    void reevaluatesAutomaticKeptSeparate() {
        PlaceStore store = new PlaceStore();
        store.save(addressPlace(31L, "fonte local", "Rua das Flores, 100", "tourist_attraction"));
        store.save(
                addressPlace(
                        32L, "eternal love spring", "Rua das Flores, 100", "tourist_attraction"));
        store.save(
                DedupCandidate.builder()
                        .id(9L)
                        .placeAId(31L)
                        .placeBId(32L)
                        .placeLowId(31L)
                        .placeHighId(32L)
                        .score(0.40)
                        .state(DedupState.KEPT_SEPARATE)
                        .build());
        EntityResolutionService resolution = resolution(store);

        new EntityResolutionJob(resolution).run();

        assertEquals(31L, store.get(32L).getMergedIntoId());
        assertEquals(9L, store.candidate(31L, 32L).getId());
        assertEquals(DedupState.MERGED, store.candidate(31L, 32L).getState());
    }

    @Test
    @DisplayName("Admin KEEP_SEPARATE is not reopened")
    void adminKeepSeparateIsNotReopened() {
        PlaceStore store = new PlaceStore();
        store.save(addressPlace(41L, "fonte local", "Rua das Flores, 100", "tourist_attraction"));
        store.save(
                addressPlace(
                        42L, "eternal love spring", "Rua das Flores, 100", "tourist_attraction"));
        store.save(
                DedupCandidate.builder()
                        .id(10L)
                        .placeAId(41L)
                        .placeBId(42L)
                        .placeLowId(41L)
                        .placeHighId(42L)
                        .score(0.40)
                        .state(DedupState.KEPT_SEPARATE)
                        .resolvedBy(7L)
                        .build());
        EntityResolutionService resolution = resolution(store);

        new EntityResolutionJob(resolution).run();

        assertEquals(null, store.get(42L).getMergedIntoId());
        assertEquals(DedupState.KEPT_SEPARATE, store.candidate(41L, 42L).getState());
    }

    private static Place addressPlace(long id, String name, String address, String category) {
        return Place.builder()
                .id(id)
                .name(name)
                .address(address)
                .category(category)
                .latitude(-29.37)
                .longitude(-50.87)
                .visibility(PlaceVisibility.PUBLISHED)
                .origin(PlaceOrigin.OSM)
                .build();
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

    private static final class PlaceStore extends MapPlaceRepository
            implements PlaceSourceLinkRepository, DedupCandidateRepository {
        private final LinkStore links = new LinkStore();
        private final Map<String, DedupCandidate> candidates = new HashMap<>();
        private final AtomicLong sequence = new AtomicLong(100);

        private PlaceStore() {
            super(new LinkedHashMap<>());
        }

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
            DedupCandidate stored =
                    candidate.getId() == null
                            ? candidate.toBuilder().id(sequence.incrementAndGet()).build()
                            : candidate;
            candidates.put(stored.getPlaceLowId() + ":" + stored.getPlaceHighId(), stored);
            return stored;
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
