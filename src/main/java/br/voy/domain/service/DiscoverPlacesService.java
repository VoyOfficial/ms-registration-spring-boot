package br.voy.domain.service;

import br.voy.domain.entity.Coordinates;
import br.voy.domain.entity.Destination;
import br.voy.domain.entity.NearbyPlaces;
import br.voy.domain.entity.Place;
import br.voy.domain.exception.InvalidPaginationTokenException;
import br.voy.domain.exception.PlaceSearchRangeExceededException;
import br.voy.domain.repository.DestinationRepository;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.usecase.DiscoverPlacesUseCase;
import br.voy.domain.utils.GeoCalculator;
import br.voy.domain.utils.PaginationTokenEncoder;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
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
            @Value("${voy.services.places.earthRadiusKM:6371.0}") double earthRadiusKm) {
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
    }

    @Override
    public NearbyPlaces discover(
            Coordinates coordinates, Integer radiusMeters, String placeType, String nextPageToken) {
        int radius = radiusMeters == null ? defaultRadiusMeters : radiusMeters;
        if (radius > maxRadiusKm * 1000d) {
            throw new PlaceSearchRangeExceededException(maxRadiusKm);
        }
        int offset = decodeOffset(nextPageToken);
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
            double distanceKm = distanceKm(coordinates, place);
            if (distanceKm > radiusKm) {
                continue;
            }
            eligible.add(present(place));
        }
        if (offset >= eligible.size() || eligible.size() - offset < pageSize) {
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
                eligible.add(present(place));
            }
        }
        eligible.sort(
                localRelevanceComparator.comparator(
                        place -> distanceKm(coordinates, place), place -> hotspotOf(place)));
        if (offset > eligible.size()) {
            offset = eligible.size();
        }
        int end = Math.min(offset + pageSize, eligible.size());
        List<Place> page = new ArrayList<>(eligible.subList(offset, end));
        String token = end < eligible.size() ? PaginationTokenEncoder.encode(end) : null;
        return new NearbyPlaces(page, token);
    }

    private int decodeOffset(String nextPageToken) {
        if (nextPageToken == null || nextPageToken.isBlank()) {
            return 0;
        }
        try {
            return PaginationTokenEncoder.decode(nextPageToken).getOffset();
        } catch (IllegalArgumentException ex) {
            throw new InvalidPaginationTokenException(ex.getMessage());
        }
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

    private static double hotspotOf(Place place) {
        if (place.getLocalScoreSignals() == null
                || !place.getLocalScoreSignals().contains("hotspot")) {
            return 0d;
        }
        int marker = place.getLocalScoreSignals().indexOf("\"hotspot\":");
        if (marker < 0) {
            return 0d;
        }
        int start = marker + "\"hotspot\":".length();
        int end = start;
        while (end < place.getLocalScoreSignals().length()
                && "0123456789.".indexOf(place.getLocalScoreSignals().charAt(end)) >= 0) {
            end++;
        }
        if (end == start) {
            return 0d;
        }
        return Double.parseDouble(place.getLocalScoreSignals().substring(start, end));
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
