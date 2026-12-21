package br.voy.domain.service;

import br.voy.domain.entity.Coordinates;
import br.voy.domain.entity.Destination;
import br.voy.domain.entity.NearbyPlaces;
import br.voy.domain.entity.Place;
import br.voy.domain.exception.InvalidDiscoverPaginationTokenException;
import br.voy.domain.exception.PlaceSearchRangeExceededException;
import br.voy.domain.repository.DestinationRepository;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.usecase.DiscoverPlacesUseCase;
import br.voy.domain.utils.DiscoverPaginationToken;
import br.voy.domain.utils.GeoCalculator;
import br.voy.domain.utils.NearbyPaginationToken;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class DiscoverPlacesService implements DiscoverPlacesUseCase {

    private final PlaceRepository placeRepository;
    private final DestinationRepository destinationRepository;
    private final DestinationResolver destinationResolver;
    private final GoogleFallbackService googleFallbackService;
    private final HardExclusionPolicy hardExclusionPolicy;
    private final LocalRelevanceComparator localRelevanceComparator;
    private final int defaultRadiusMeters;
    private final int pageSize;
    private final double maxRadiusKm;
    private final double earthRadiusKm;
    private final long paginationTtlSeconds;

    @Autowired
    public DiscoverPlacesService(
            PlaceRepository placeRepository,
            DestinationRepository destinationRepository,
            DestinationResolver destinationResolver,
            GoogleFallbackService googleFallbackService,
            HardExclusionPolicy hardExclusionPolicy,
            LocalRelevanceComparator localRelevanceComparator,
            @Value("${voy.places.v2.default-radius-meters:10000}") int defaultRadiusMeters,
            @Value("${voy.services.places.nearbyPageSize:20}") int pageSize,
            @Value("${voy.services.places.limitMaxBoundingBox:50}") double maxRadiusKm,
            @Value("${voy.services.places.earthRadiusKM:6371.0}") double earthRadiusKm,
            @Value("${voy.security.pagination.ttl-seconds:1800}") long paginationTtlSeconds) {
        this.placeRepository = placeRepository;
        this.destinationRepository = destinationRepository;
        this.destinationResolver = destinationResolver;
        this.googleFallbackService = googleFallbackService;
        this.hardExclusionPolicy = hardExclusionPolicy;
        this.localRelevanceComparator = localRelevanceComparator;
        this.defaultRadiusMeters = defaultRadiusMeters;
        this.pageSize = pageSize;
        this.maxRadiusKm = maxRadiusKm;
        this.earthRadiusKm = earthRadiusKm;
        this.paginationTtlSeconds = paginationTtlSeconds;
    }

    public DiscoverPlacesService(
            PlaceRepository placeRepository,
            DestinationRepository destinationRepository,
            DestinationResolver destinationResolver,
            GoogleFallbackService googleFallbackService,
            HardExclusionPolicy hardExclusionPolicy,
            LocalRelevanceComparator localRelevanceComparator,
            int defaultRadiusMeters,
            int pageSize,
            double maxRadiusKm,
            double earthRadiusKm) {
        this(
                placeRepository,
                destinationRepository,
                destinationResolver,
                googleFallbackService,
                hardExclusionPolicy,
                localRelevanceComparator,
                defaultRadiusMeters,
                pageSize,
                maxRadiusKm,
                earthRadiusKm,
                1800L);
    }

    @Override
    public NearbyPlaces discover(
            Coordinates coordinates, Integer radiusMeters, String placeType, String nextPageToken) {
        int radius = radiusMeters == null ? defaultRadiusMeters : radiusMeters;
        if (radius > maxRadiusKm * 1000d) {
            throw new PlaceSearchRangeExceededException(maxRadiusKm);
        }
        NearbyPaginationToken.QueryBinding binding =
                NearbyPaginationToken.bindingOf(
                        coordinates.getLatitude(), coordinates.getLongitude(), radius, placeType);
        if (nextPageToken != null && !nextPageToken.isBlank()) {
            return pageSnapshot(coordinates, radius, placeType, binding, nextPageToken);
        }
        List<Place> eligible = loadEligible(coordinates, radius, placeType);
        if (eligible.size() < pageSize) {
            eligible = appendFallback(eligible, coordinates, radius, placeType);
        }
        eligible.sort(
                localRelevanceComparator.comparator(
                        place -> distanceKm(coordinates, place), place -> hotspotOf(place)));
        return pageOf(eligible, 0, binding);
    }

    private NearbyPlaces pageSnapshot(
            Coordinates coordinates,
            int radius,
            String placeType,
            NearbyPaginationToken.QueryBinding binding,
            String nextPageToken) {
        DiscoverPaginationToken.State state;
        try {
            state = DiscoverPaginationToken.decode(nextPageToken, System.currentTimeMillis());
        } catch (InvalidDiscoverPaginationTokenException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw new InvalidDiscoverPaginationTokenException(ex.getMessage());
        }
        if (!binding.equals(state.binding())) {
            throw new InvalidDiscoverPaginationTokenException("query mismatch");
        }
        List<Place> snapshot =
                loadSnapshot(state.snapshotPlaceIds(), coordinates, radius, placeType);
        return pageOf(snapshot, state.offset(), binding);
    }

    private List<Place> loadEligible(Coordinates coordinates, int radius, String placeType) {
        double radiusKm = radius / 1000d;
        List<Place> fromDatabase =
                placeRepository.findNearbyPlacesByCoordinates(
                        coordinates.getLatitude(), coordinates.getLongitude(), radius);
        if (fromDatabase == null) {
            fromDatabase = List.of();
        }
        List<Place> eligible = new ArrayList<>();
        for (Place place : fromDatabase) {
            if (hardExclusionPolicy.isExcluded(place) || !matchesType(place, placeType)) {
                continue;
            }
            if (distanceKm(coordinates, place) > radiusKm) {
                continue;
            }
            eligible.add(present(place));
        }
        return eligible;
    }

    private List<Place> appendFallback(
            List<Place> eligible, Coordinates coordinates, int radius, String placeType) {
        Destination destination =
                destinationResolver.resolve(
                        coordinates.getLatitude(),
                        coordinates.getLongitude(),
                        destinationRepository.findAll());
        List<Place> fallback =
                googleFallbackService.supplement(destination, coordinates, radius, placeType);
        Set<Long> seenIds = new HashSet<>();
        for (Place place : eligible) {
            if (place.getId() != null) {
                seenIds.add(place.getId());
            }
        }
        double radiusKm = radius / 1000d;
        List<Place> combined = new ArrayList<>(eligible);
        for (Place place : fallback) {
            if (place.getId() != null && !seenIds.add(place.getId())) {
                continue;
            }
            if (hardExclusionPolicy.isExcluded(place)) {
                continue;
            }
            if (distanceKm(coordinates, place) > radiusKm) {
                continue;
            }
            combined.add(present(place));
        }
        return combined;
    }

    private List<Place> loadSnapshot(
            List<Long> ids, Coordinates coordinates, int radius, String placeType) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        Map<Long, Place> byId = new HashMap<>();
        for (Place place : placeRepository.findPlacesByIds(ids)) {
            byId.put(place.getId(), place);
        }
        double radiusKm = radius / 1000d;
        List<Place> snapshot = new ArrayList<>();
        for (Long id : ids) {
            Place place = byId.get(id);
            if (place == null) {
                continue;
            }
            if (hardExclusionPolicy.isExcluded(place) || !matchesType(place, placeType)) {
                continue;
            }
            if (distanceKm(coordinates, place) > radiusKm) {
                continue;
            }
            snapshot.add(present(place));
        }
        return snapshot;
    }

    private NearbyPlaces pageOf(
            List<Place> eligible, int offset, NearbyPaginationToken.QueryBinding binding) {
        if (offset > eligible.size()) {
            offset = eligible.size();
        }
        int end = Math.min(offset + pageSize, eligible.size());
        List<Place> page = new ArrayList<>(eligible.subList(offset, end));
        String token = null;
        if (end < eligible.size()) {
            List<Long> snapshot = new ArrayList<>();
            for (Place place : eligible) {
                if (place.getId() != null) {
                    snapshot.add(place.getId());
                }
            }
            token =
                    DiscoverPaginationToken.encode(
                            new DiscoverPaginationToken.State(
                                    binding,
                                    end,
                                    snapshot,
                                    System.currentTimeMillis() + paginationTtlSeconds * 1000L));
        }
        return new NearbyPlaces(page, token);
    }

    private Place present(Place place) {
        boolean stale =
                place.getGoogleExpiresAt() == null
                        || place.getGoogleExpiresAt().isBefore(LocalDateTime.now());
        boolean lastResort = place.isLastResort() || place.getExpiresAt() != null;
        return place.toBuilder().googleStale(stale).lastResort(lastResort).build();
    }

    private double distanceKm(Coordinates coordinates, Place place) {
        return GeoCalculator.haversineKm(
                coordinates.getLatitude(),
                coordinates.getLongitude(),
                place.getLatitude(),
                place.getLongitude(),
                earthRadiusKm);
    }

    private static final ObjectMapper SIGNALS = new ObjectMapper();

    private static double hotspotOf(Place place) {
        if (place.getLocalScoreSignals() == null || place.getLocalScoreSignals().isBlank()) {
            return 0d;
        }
        try {
            JsonNode hotspot = SIGNALS.readTree(place.getLocalScoreSignals()).get("hotspot");
            if (hotspot == null || !hotspot.isNumber()) {
                return 0d;
            }
            return hotspot.asDouble();
        } catch (Exception ex) {
            return 0d;
        }
    }

    private static boolean matchesType(Place place, String placeType) {
        if (placeType == null || placeType.isBlank()) {
            return true;
        }
        if (placeType.equalsIgnoreCase(place.getCategory())) {
            return true;
        }
        String types = place.getGoogleTypes();
        if (types == null) {
            return false;
        }
        for (String type : types.split(",")) {
            if (type.trim().equalsIgnoreCase(placeType.trim())) {
                return true;
            }
        }
        return false;
    }
}
