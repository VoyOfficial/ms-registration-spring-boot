package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import br.voy.domain.entity.GeoPolygon;
import br.voy.domain.entity.OpenPlaceRecord;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceOrigin;
import br.voy.domain.entity.PlaceSource;
import br.voy.domain.entity.PlaceSourceLink;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.repository.PlaceSourceLinkRepository;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OpenDataIngestionServiceTest {

    private static final String SQUARE =
            "{\"type\":\"Polygon\",\"coordinates\":[[[-50.0,-29.0],[-49.0,-29.0],[-49.0,-28.0],[-50.0,-28.0],[-50.0,-29.0]]]}";

    @Mock private PlaceRepository placeRepository;
    @Mock private PlaceSourceLinkRepository linkRepository;

    @Test
    @DisplayName("Open records become real rows and a second run does not duplicate them")
    void ingestIsIdempotentAndKeepsOrigin() {
        MemoryPlaces memory = new MemoryPlaces();
        OpenDataIngestionService service = new OpenDataIngestionService(memory, memory.links());
        GeoPolygon polygon = GeoPolygon.parse(SQUARE);
        OpenPlaceRecord osm =
                OpenPlaceRecord.builder()
                        .externalId("node/1")
                        .name("Cafe")
                        .latitude(-28.5)
                        .longitude(-49.5)
                        .category("cafe")
                        .source(PlaceSource.OSM)
                        .build();
        OpenPlaceRecord cadastur =
                osm.toBuilder()
                        .externalId("cad-1")
                        .source(PlaceSource.CADASTUR)
                        .name("Pousada")
                        .build();

        assertEquals(2, service.ingest(List.of(osm, cadastur), polygon, 3));
        assertEquals(0, service.ingest(List.of(osm, cadastur), polygon, 3));

        assertEquals(2, memory.places.size());
        assertFalse(memory.places.get(1L).isLocal());
        assertEquals(PlaceOrigin.OSM, memory.places.get(1L).getOrigin());
        assertEquals(PlaceOrigin.CADASTUR, memory.places.get(2L).getOrigin());
        assertEquals("Cafe", memory.places.get(1L).getName());
    }

    @Test
    @DisplayName("Re-ingestion keeps a curator proof of is_local")
    void reingestKeepsCuratorLocalFlag() {
        MemoryPlaces memory = new MemoryPlaces();
        OpenDataIngestionService service = new OpenDataIngestionService(memory, memory.links());
        GeoPolygon polygon = GeoPolygon.parse(SQUARE);
        OpenPlaceRecord osm =
                OpenPlaceRecord.builder()
                        .externalId("node/local")
                        .name("Cafe")
                        .latitude(-28.5)
                        .longitude(-49.5)
                        .category("cafe")
                        .source(PlaceSource.OSM)
                        .build();
        service.ingest(List.of(osm), polygon, 3);
        Place curated = memory.places.get(1L).toBuilder().local(true).build();
        memory.places.put(1L, curated);

        service.ingest(List.of(osm.toBuilder().name("Cafe do Largo").build()), polygon, 3);

        assertTrue(memory.places.get(1L).isLocal());
        assertEquals("Cafe do Largo", memory.places.get(1L).getName());
        assertEquals(PlaceOrigin.OSM, memory.places.get(1L).getOrigin());
    }

    @Test
    @DisplayName("A record 40km outside the polygon is not stored")
    void ignoresRecordsOutsideTheDestination() {
        OpenDataIngestionService service =
                new OpenDataIngestionService(placeRepository, linkRepository);
        OpenPlaceRecord far =
                OpenPlaceRecord.builder()
                        .externalId("node/far")
                        .name("Far")
                        .latitude(-29.4)
                        .longitude(-50.4)
                        .category("cafe")
                        .source(PlaceSource.OSM)
                        .build();

        assertEquals(0, service.ingest(List.of(far), GeoPolygon.parse(SQUARE), 3));
        verify(placeRepository, never()).savePlace(any());
    }

    @Test
    @DisplayName("FSQ OS is stored as its own origin")
    void storesFsqOs() {
        MemoryPlaces memory = new MemoryPlaces();
        OpenDataIngestionService service = new OpenDataIngestionService(memory, memory.links());
        OpenPlaceRecord fsq =
                OpenPlaceRecord.builder()
                        .externalId("fsq-1")
                        .name("Padaria")
                        .latitude(-28.5)
                        .longitude(-49.5)
                        .category("bakery")
                        .source(PlaceSource.FSQ_OS)
                        .build();

        service.ingest(List.of(fsq), GeoPolygon.parse(SQUARE), 3);

        assertEquals(PlaceOrigin.FSQ_OS, memory.places.get(1L).getOrigin());
        assertEquals(-28.5, memory.places.get(1L).getLatitude());
        assertTrue(memory.contains("FSQ_OS:fsq-1"));
    }

    private static final class MemoryPlaces implements PlaceRepository {
        private final Map<Long, Place> places = new HashMap<>();
        private final Map<String, PlaceSourceLink> links = new HashMap<>();
        private final AtomicLong ids = new AtomicLong();

        private PlaceSourceLinkRepository links() {
            return new PlaceSourceLinkRepository() {
                @Override
                public PlaceSourceLink save(PlaceSourceLink link) {
                    links.put(link.getSource() + ":" + link.getExternalId(), link);
                    return link;
                }

                @Override
                public java.util.Optional<PlaceSourceLink> findBySourceAndExternalId(
                        PlaceSource source, String externalId) {
                    return java.util.Optional.ofNullable(links.get(source + ":" + externalId));
                }

                @Override
                public List<PlaceSourceLink> findByPlaceId(Long placeId) {
                    return List.of();
                }

                @Override
                public List<PlaceSourceLink> findByPlaceIds(List<Long> placeIds) {
                    return new ArrayList<>(links.values());
                }
            };
        }

        private boolean contains(String key) {
            return links.containsKey(key);
        }

        @Override
        public Place savePlace(Place placeDomain) {
            long id = placeDomain.getId() == null ? ids.incrementAndGet() : placeDomain.getId();
            Place saved = placeDomain.toBuilder().id(id).build();
            places.put(id, saved);
            return saved;
        }

        @Override
        public br.voy.domain.entity.PlacePhoto savePlacePhoto(
                Long placeId, br.voy.domain.entity.PlacePhoto placePhoto) {
            return placePhoto;
        }

        @Override
        public List<br.voy.domain.entity.PlacePhoto> saveAllPlacePhoto(
                Long placeId, List<br.voy.domain.entity.PlacePhoto> placePhoto) {
            return placePhoto;
        }

        @Override
        public List<Place> findPlacesByIds(List<Long> placeIds) {
            return List.of();
        }

        @Override
        public java.util.Optional<Place> findPlaceById(Long placeId) {
            return java.util.Optional.ofNullable(places.get(placeId));
        }

        @Override
        public java.util.Optional<br.voy.domain.entity.PlacePhoto> findPlacePhotoById(
                Long photoId) {
            return java.util.Optional.empty();
        }

        @Override
        public java.util.Optional<List<br.voy.domain.entity.PlacePhoto>> findAllPlacePhotoById(
                Long placeId) {
            return java.util.Optional.empty();
        }

        @Override
        public java.util.Optional<List<Place>> findPlaceByCity(String city) {
            return java.util.Optional.empty();
        }

        @Override
        public java.util.Optional<Place> findPlaceByGooglePlaceId(String googlePlaceId) {
            return java.util.Optional.empty();
        }

        @Override
        public List<Place> findPlacesByGooglePlaceIds(List<String> googlePlaceIds) {
            return List.of();
        }

        @Override
        public java.util.Optional<List<Place>> findPlacesWithinBoundingBox(
                br.voy.domain.utils.BoundingBox boundingBox) {
            return java.util.Optional.empty();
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
        public List<Place> findByLocalScoreGreaterThan(java.math.BigDecimal minScore) {
            return List.of();
        }

        @Override
        public List<Place> findResolvablePlaces() {
            List<Place> resolvable = new ArrayList<>();
            for (Place place : places.values()) {
                if (place.getMergedIntoId() == null
                        && place.getVisibility()
                                != br.voy.domain.entity.PlaceVisibility.PENDING_REVIEW) {
                    resolvable.add(place);
                }
            }
            return resolvable;
        }

        @Override
        public List<Place> findExpiredGooglePlaces(java.time.LocalDateTime now) {
            return List.of();
        }
    }
}
