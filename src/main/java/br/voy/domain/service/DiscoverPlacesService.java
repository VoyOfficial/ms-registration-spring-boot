package br.voy.domain.service;

import br.voy.domain.entity.Coordinates;
import br.voy.domain.entity.Destination;
import br.voy.domain.entity.DiscoverSnapshot;
import br.voy.domain.entity.NearbyPlaces;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceOrigin;
import br.voy.domain.exception.InvalidDiscoverPaginationTokenException;
import br.voy.domain.exception.InvalidDiscoverRadiusException;
import br.voy.domain.exception.PlaceSearchRangeExceededException;
import br.voy.domain.ports.DiscoverSnapshotPort;
import br.voy.domain.ports.LocalScoreSignalsPort;
import br.voy.domain.repository.DestinationRepository;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.usecase.DiscoverPlacesUseCase;
import br.voy.domain.utils.DiscoverPaginationToken;
import br.voy.domain.utils.GeoCalculator;
import br.voy.domain.utils.NearbyPaginationToken;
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
    private final DiscoverSnapshotPort snapshotPort;
    private final LocalScoreSignalsPort localScoreSignalsPort;
    private final LocalFirstRanker localFirstRanker;
    private final int defaultRadiusMeters;
    private final int pageSize;
    private final double maxRadiusKm;
    private final double earthRadiusKm;
    private final long paginationTtlSeconds;
    private final long fallbackTimeoutMs;

    @Autowired
    public DiscoverPlacesService(
            PlaceRepository placeRepository,
            DestinationRepository destinationRepository,
            DestinationResolver destinationResolver,
            GoogleFallbackService googleFallbackService,
            HardExclusionPolicy hardExclusionPolicy,
            LocalRelevanceComparator localRelevanceComparator,
            DiscoverSnapshotPort snapshotPort,
            LocalScoreSignalsPort localScoreSignalsPort,
            LocalFirstRanker localFirstRanker,
            @Value("${voy.places.v2.default-radius-meters:10000}") int defaultRadiusMeters,
            @Value("${voy.services.places.nearbyPageSize:20}") int pageSize,
            @Value("${voy.services.places.limitMaxBoundingBox:50}") double maxRadiusKm,
            @Value("${voy.services.places.earthRadiusKM:6371.0}") double earthRadiusKm,
            @Value("${voy.security.pagination.ttl-seconds:1800}") long paginationTtlSeconds,
            @Value("${voy.places.fallback.timeout-ms:5000}") long fallbackTimeoutMs) {
        this.placeRepository = placeRepository;
        this.destinationRepository = destinationRepository;
        this.destinationResolver = destinationResolver;
        this.googleFallbackService = googleFallbackService;
        this.hardExclusionPolicy = hardExclusionPolicy;
        this.localRelevanceComparator = localRelevanceComparator;
        this.snapshotPort = snapshotPort;
        this.localScoreSignalsPort = localScoreSignalsPort;
        this.localFirstRanker = localFirstRanker;
        this.defaultRadiusMeters = defaultRadiusMeters;
        this.pageSize = pageSize;
        this.maxRadiusKm = maxRadiusKm;
        this.earthRadiusKm = earthRadiusKm;
        this.paginationTtlSeconds = paginationTtlSeconds;
        this.fallbackTimeoutMs = fallbackTimeoutMs;
    }

    @Override
    public NearbyPlaces discover(
            Coordinates coordinates, Integer radiusMeters, String placeType, String nextPageToken) {
        int radius = radiusMeters == null ? defaultRadiusMeters : radiusMeters;
        if (radius <= 0) {
            throw new InvalidDiscoverRadiusException();
        }
        if (radius > maxRadiusKm * 1000d) {
            throw new PlaceSearchRangeExceededException(maxRadiusKm);
        }
        NearbyPaginationToken.QueryBinding binding =
                NearbyPaginationToken.bindingOf(
                        coordinates.getLatitude(), coordinates.getLongitude(), radius, placeType);
        long started = System.currentTimeMillis();
        if (nextPageToken != null && !nextPageToken.isBlank()) {
            return pageSnapshot(binding, nextPageToken, started);
        }
        List<Place> eligible = loadEligible(coordinates, radius, placeType);
        if (eligible.size() < pageSize) {
            eligible = appendFallback(eligible, coordinates, radius, placeType);
            eligible = dropClosedAfterFallback(eligible);
        }
        eligible.sort(
                localRelevanceComparator.comparator(
                        place -> distanceKm(coordinates, place),
                        place -> localScoreSignalsPort.hotspotOf(place.getLocalScoreSignals())));
        List<Long> frozen = new ArrayList<>();
        List<Long> lastResortIds = new ArrayList<>();
        Map<Long, Place> overlay = new HashMap<>();
        for (Place place : eligible) {
            if (place.getId() != null) {
                frozen.add(place.getId());
                overlay.put(place.getId(), place);
                if (place.isLastResort()) {
                    lastResortIds.add(place.getId());
                }
            }
        }
        long expires = System.currentTimeMillis() + paginationTtlSeconds * 1000L;
        String key = "";
        if (frozen.size() > pageSize) {
            key = snapshotPort.put(frozen, lastResortIds, expires).orElse("");
        }
        return pageFrozen(
                frozen, 0, binding, key, expires, overlay, new HashSet<>(lastResortIds), started);
    }

    private NearbyPlaces pageSnapshot(
            NearbyPaginationToken.QueryBinding binding, String nextPageToken, long started) {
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
        DiscoverSnapshot snapshot =
                snapshotPort
                        .get(state.snapshotKey(), System.currentTimeMillis())
                        .orElseThrow(
                                () ->
                                        new InvalidDiscoverPaginationTokenException(
                                                "expired snapshot"));
        Set<Long> lastResort =
                snapshot.getLastResortIds() == null
                        ? Set.of()
                        : new HashSet<>(snapshot.getLastResortIds());
        return pageFrozen(
                snapshot.getPlaceIds(),
                state.offset(),
                binding,
                snapshot.getId(),
                snapshot.getExpiresAtEpochMillis(),
                null,
                lastResort,
                started);
    }

    private List<Place> loadEligible(Coordinates coordinates, int radius, String placeType) {
        double radiusKm = radius / 1000d;
        List<Place> fromDatabase =
                placeRepository.findNearbyPlacesByCoordinates(
                        coordinates.getLatitude(), coordinates.getLongitude(), radius);
        if (fromDatabase == null) {
            fromDatabase = List.of();
        }
        Destination destination = resolveDestination(coordinates);
        String destinationName = destination == null ? null : destination.getName();
        Long destinationId = destination == null ? null : destination.getId();
        List<Place> candidates = new ArrayList<>();
        for (Place place : fromDatabase) {
            if (hardExclusionPolicy.isExcluded(place) || !matchesType(place, placeType)) {
                continue;
            }
            if (distanceKm(coordinates, place) > radiusKm) {
                continue;
            }
            if (!localFirstRanker.isVisit(place, destinationName)) {
                continue;
            }
            candidates.add(place);
        }
        List<Place> eligible = new ArrayList<>();
        for (Place place : localFirstRanker.views(candidates, destinationName, destinationId)) {
            eligible.add(present(place, false));
        }
        return eligible;
    }

    private Destination resolveDestination(Coordinates coordinates) {
        return destinationResolver.resolve(
                coordinates.getLatitude(),
                coordinates.getLongitude(),
                destinationRepository.findAll());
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
        Map<Long, Integer> indexById = new HashMap<>();
        List<Place> combined = new ArrayList<>(eligible);
        for (int index = 0; index < combined.size(); index++) {
            if (combined.get(index).getId() != null) {
                indexById.put(combined.get(index).getId(), index);
            }
        }
        double radiusKm = radius / 1000d;
        String destinationName = destination == null ? null : destination.getName();
        Long destinationId = destination == null ? null : destination.getId();
        List<Place> pending = new ArrayList<>();
        List<Boolean> pendingLastResort = new ArrayList<>();
        List<Integer> replaceAt = new ArrayList<>();
        for (Place place : fallback) {
            boolean lastResort = place.isLastResort();
            if (place.getId() != null && indexById.containsKey(place.getId())) {
                pending.add(place);
                pendingLastResort.add(lastResort);
                replaceAt.add(indexById.get(place.getId()));
                continue;
            }
            if (hardExclusionPolicy.isExcluded(place) || !matchesType(place, placeType)) {
                continue;
            }
            if (distanceKm(coordinates, place) > radiusKm) {
                continue;
            }
            if (!localFirstRanker.isVisit(place, destinationName)) {
                continue;
            }
            pending.add(place);
            pendingLastResort.add(lastResort);
            replaceAt.add(-1);
        }
        List<Place> ranked = localFirstRanker.views(pending, destinationName, destinationId);
        for (int index = 0; index < ranked.size(); index++) {
            Place viewed = present(ranked.get(index), pendingLastResort.get(index));
            int slot = replaceAt.get(index);
            if (slot >= 0) {
                combined.set(slot, viewed);
            } else {
                if (viewed.getId() != null) {
                    indexById.put(viewed.getId(), combined.size());
                }
                combined.add(viewed);
            }
        }
        return combined;
    }

    private List<Place> dropClosedAfterFallback(List<Place> places) {
        List<Long> ids = new ArrayList<>();
        for (Place place : places) {
            if (place.getId() != null) {
                ids.add(place.getId());
            }
        }
        Map<Long, Place> freshById = new HashMap<>();
        if (!ids.isEmpty()) {
            for (Place fresh : placeRepository.findPlacesByIds(ids)) {
                if (fresh.getId() != null) {
                    freshById.put(fresh.getId(), fresh);
                }
            }
        }
        List<Place> kept = new ArrayList<>();
        for (Place place : places) {
            Place fresh =
                    place.getId() == null ? place : freshById.getOrDefault(place.getId(), place);
            if (!hardExclusionPolicy.isExcluded(fresh)) {
                kept.add(place);
            }
        }
        return kept;
    }

    private NearbyPlaces pageFrozen(
            List<Long> frozen,
            int offset,
            NearbyPaginationToken.QueryBinding binding,
            String snapshotKey,
            long expiresAtEpochMillis,
            Map<Long, Place> overlay,
            Set<Long> lastResortIds,
            long started) {
        if (offset > frozen.size()) {
            offset = frozen.size();
        }
        int end = Math.min(offset + pageSize, frozen.size());
        List<Long> slice = frozen.subList(offset, end);
        Map<Long, Place> byId = new HashMap<>();
        if (overlay != null) {
            byId.putAll(overlay);
        } else if (!slice.isEmpty()) {
            List<Place> loaded = placeRepository.findPlacesByIds(slice);
            List<Place> lastResortPlaces = new ArrayList<>();
            for (Place place : loaded) {
                if (lastResortIds.contains(place.getId())) {
                    lastResortPlaces.add(place);
                } else {
                    byId.put(place.getId(), place);
                }
            }
            long remaining = fallbackTimeoutMs - (System.currentTimeMillis() - started);
            List<Place> pictured = googleFallbackService.attachPhotos(lastResortPlaces, remaining);
            remaining = fallbackTimeoutMs - (System.currentTimeMillis() - started);
            for (Place scored : googleFallbackService.attachScores(pictured, remaining)) {
                byId.put(scored.getId(), scored);
            }
        }
        List<Place> loadedPage = new ArrayList<>();
        List<Boolean> pageLastResortFlags = new ArrayList<>();
        Long pageDestinationId = null;
        for (Long id : slice) {
            Place place = byId.get(id);
            if (place == null || hardExclusionPolicy.isExcluded(place)) {
                continue;
            }
            loadedPage.add(place);
            pageLastResortFlags.add(lastResortIds.contains(id));
            if (pageDestinationId == null) {
                pageDestinationId = place.getDestinationId();
            }
        }
        List<Place> rankedPage = localFirstRanker.views(loadedPage, null, pageDestinationId);
        List<Place> page = new ArrayList<>();
        for (int index = 0; index < rankedPage.size(); index++) {
            page.add(present(rankedPage.get(index), pageLastResortFlags.get(index)));
        }
        if (overlay != null) {
            List<Place> pageLastResort = new ArrayList<>();
            for (Place place : page) {
                if (place.getId() != null && lastResortIds.contains(place.getId())) {
                    pageLastResort.add(place);
                }
            }
            if (!pageLastResort.isEmpty()) {
                long remaining = fallbackTimeoutMs - (System.currentTimeMillis() - started);
                Map<Long, Place> pictured = new HashMap<>();
                for (Place place : googleFallbackService.attachPhotos(pageLastResort, remaining)) {
                    pictured.put(place.getId(), place);
                }
                for (int index = 0; index < page.size(); index++) {
                    Place replacement = pictured.get(page.get(index).getId());
                    if (replacement != null) {
                        page.set(index, present(replacement, true));
                    }
                }
            }
        }
        String token = null;
        if (end < frozen.size() && snapshotKey != null && !snapshotKey.isBlank()) {
            token =
                    DiscoverPaginationToken.encode(
                            new DiscoverPaginationToken.State(
                                    binding, end, snapshotKey, expiresAtEpochMillis));
        }
        return new NearbyPlaces(page, token);
    }

    private Place present(Place place, boolean lastResort) {
        boolean googleProvenance =
                place.getOrigin() == PlaceOrigin.GOOGLE
                        || (place.getGooglePlaceId() != null
                                && !place.getGooglePlaceId().isBlank());
        boolean stale =
                googleProvenance
                        && (place.getGoogleExpiresAt() == null
                                || place.getGoogleExpiresAt().isBefore(LocalDateTime.now()));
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

    private static boolean matchesType(Place place, String placeType) {
        return GoogleFallbackTypes.matches(place, placeType);
    }
}
