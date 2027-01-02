package br.voy.domain.service;

import br.voy.domain.entity.Coordinates;
import br.voy.domain.entity.NearbyPlaces;
import br.voy.domain.entity.Place;
import br.voy.domain.exception.InvalidPaginationTokenException;
import br.voy.domain.exception.googlePlaces.NearbyPlaceInvalidRequestApiClientException;
import br.voy.domain.ports.GooglePlacesPort;
import br.voy.domain.ports.LocalScoreSignalsPort;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.usecase.GetNearbyPlacesUseCase;
import br.voy.domain.utils.GeoCalculator;
import br.voy.domain.utils.NearbyPaginationToken;
import br.voy.domain.utils.NearbyPaginationToken.Cursor;
import br.voy.domain.utils.NearbyPaginationToken.QueryBinding;
import br.voy.domain.utils.NearbyPaginationToken.State;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.LongConsumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class GetNearbyPlacesService implements GetNearbyPlacesUseCase {

    /**
     * Google's nearby {@code next_page_token} is rejected for about two seconds after it is issued.
     * Retry only that case; a first-page INVALID_REQUEST still fails immediately.
     */
    static final long[] GOOGLE_PAGE_TOKEN_RETRY_DELAYS_MILLIS = {2_000L, 2_000L};

    private final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Value("${voy.services.places.nearbyPageSize:20}")
    private int pageSize;

    @Value("${voy.security.pagination.ttl-seconds:1800}")
    private long paginationTtlSeconds = 1800;

    @Value("${voy.services.places.earthRadiusKM:6371.0}")
    private double earthRadiusKm = 6371.0;

    @Value("${voy.places.v2.nearby-enabled:true}")
    private boolean nearbyRankingEnabled = false;

    LongConsumer retryPause = this::pauseMillis;

    @Autowired GooglePlacesPort googlePlacesPort;

    @Autowired PlaceRepository placeRepository;

    @Autowired PlacePersistService placePersistService;

    @Autowired(required = false)
    private HardExclusionPolicy hardExclusionPolicy = new HardExclusionPolicy();

    @Autowired(required = false)
    private LocalRelevanceComparator localRelevanceComparator = new LocalRelevanceComparator();

    @Autowired(required = false)
    private LocalScoreSignalsPort localScoreSignalsPort;

    @Override
    public NearbyPlaces getNearbyPlaces(
            Coordinates coordinates, Integer radius, String placeType, String nextPageToken) {

        logger.info(
                "GET NEARBY PLACES SERVICE - GET NEARBY PLACES START - Coordinates: {}, Radius: {}, PlaceType: {}, HasPageToken: {}",
                coordinates,
                radius,
                placeType,
                nextPageToken != null && !nextPageToken.isBlank());

        QueryBinding binding =
                NearbyPaginationToken.bindingOf(
                        coordinates.getLatitude(), coordinates.getLongitude(), radius, placeType);
        Coordinates center =
                new Coordinates(
                        NearbyPaginationToken.unscaleCoordinate(binding.latitudeE4()),
                        NearbyPaginationToken.unscaleCoordinate(binding.longitudeE4()));
        State state = readState(nextPageToken, binding);

        List<Place> dbPlaces =
                placeRepository.findNearbyPlacesByCoordinates(
                        center.getLatitude(), center.getLongitude(), radius);
        long snapshotMaxId = state == null ? maxPlaceId(dbPlaces) : state.snapshotMaxId();
        List<Place> snapshot = snapshotPlaces(dbPlaces, snapshotMaxId, placeType, center);
        Map<String, Place> dbByGoogleId =
                withPendingOutsideRadius(pendingIds(state), indexByGooglePlaceId(dbPlaces));

        Cursor cursor = state == null ? null : state.cursor();
        List<String> pending = pendingIds(state);
        String googleToken = state == null ? null : state.googleNextPageToken();
        boolean googleExhausted = state != null && state.googleExhausted();

        PageWindow window = compose(snapshot, cursor, pending, List.of(), dbByGoogleId, center);
        if (window.places().size() < pageSize && !googleExhausted) {
            NearbyPlaces googleResponse =
                    fetchGoogle(center, radius, binding.placeType(), googleToken);
            List<Place> googlePlaces =
                    googleResponse.getPlaces() == null ? List.of() : googleResponse.getPlaces();
            if (!googlePlaces.isEmpty()) {
                persistGooglePlaces(googlePlaces, placeType);
            }
            window = compose(snapshot, cursor, pending, googlePlaces, dbByGoogleId, center);
            googleToken = blankToNull(googleResponse.getNextTokenPage());
            googleExhausted = googleToken == null;
        }

        String nextToken = null;
        if (hasSnapshotAfter(snapshot, window.cursor(), center)
                || !window.pendingGooglePlaceIds().isEmpty()
                || !googleExhausted) {
            long expiresAt = System.currentTimeMillis() + paginationTtlSeconds * 1000L;
            nextToken =
                    NearbyPaginationToken.encode(
                            new State(
                                    binding,
                                    snapshotMaxId,
                                    window.cursor(),
                                    window.pendingGooglePlaceIds(),
                                    googleToken,
                                    googleExhausted,
                                    expiresAt),
                            nearbyRankingEnabled);
        }

        return new NearbyPlaces(window.places(), nextToken);
    }

    private State readState(String token, QueryBinding binding) {
        if (token == null || token.isBlank()) {
            return null;
        }
        try {
            State state =
                    NearbyPaginationToken.decode(
                            token, System.currentTimeMillis(), nearbyRankingEnabled);
            if (!state.binding().equals(binding)) {
                logger.info(
                        "GET NEARBY PLACES SERVICE - Pagination search changed, rejecting the token");
                throw new InvalidPaginationTokenException("search changed");
            }
            return state;
        } catch (InvalidPaginationTokenException ex) {
            logger.warn(
                    "GET NEARBY PLACES SERVICE - Rejected pagination token: {}", ex.getReason());
            throw ex;
        }
    }

    private static List<String> pendingIds(State state) {
        if (state == null || state.pendingGooglePlaceIds() == null) {
            return List.of();
        }
        return state.pendingGooglePlaceIds();
    }

    private Map<String, Place> withPendingOutsideRadius(
            List<String> pendingIds, Map<String, Place> nearbyByGoogleId) {
        List<String> missing = new ArrayList<>();
        for (String googlePlaceId : pendingIds) {
            if (googlePlaceId != null
                    && !googlePlaceId.isBlank()
                    && !nearbyByGoogleId.containsKey(googlePlaceId)) {
                missing.add(googlePlaceId);
            }
        }
        if (missing.isEmpty()) {
            return nearbyByGoogleId;
        }
        Map<String, Place> merged = new HashMap<>(nearbyByGoogleId);
        for (Place place : placeRepository.findPlacesByGooglePlaceIds(missing)) {
            if (place.getGooglePlaceId() != null) {
                merged.putIfAbsent(place.getGooglePlaceId(), place);
            }
        }
        return merged;
    }

    private NearbyPlaces fetchGoogle(
            Coordinates center, Integer radius, String placeType, String googlePageToken) {
        String pageToken = blankToNull(googlePageToken);
        int attempts = pageToken == null ? 1 : GOOGLE_PAGE_TOKEN_RETRY_DELAYS_MILLIS.length + 1;
        for (int attempt = 1; attempt <= attempts; attempt++) {
            try {
                return googlePlacesPort.getNearbyPlaces(center, radius, placeType, pageToken);
            } catch (NearbyPlaceInvalidRequestApiClientException ex) {
                if (attempt == attempts) {
                    throw ex;
                }
                long delay = GOOGLE_PAGE_TOKEN_RETRY_DELAYS_MILLIS[attempt - 1];
                logger.info(
                        "GET NEARBY PLACES SERVICE - Google page token not ready, retrying in {} ms (attempt {})",
                        delay,
                        attempt);
                retryPause.accept(delay);
            }
        }
        throw new IllegalStateException("Google nearby page retry ended without a result");
    }

    private PageWindow compose(
            List<Place> snapshot,
            Cursor cursor,
            List<String> pendingIds,
            List<Place> freshGoogle,
            Map<String, Place> dbByGoogleId,
            Coordinates center) {
        Set<String> snapshotGoogleIds = new HashSet<>();
        for (Place place : snapshot) {
            if (place.getGooglePlaceId() != null) {
                snapshotGoogleIds.add(place.getGooglePlaceId());
            }
        }

        Map<String, Place> pendingById = new LinkedHashMap<>();
        List<String> unresolvedPending = new ArrayList<>();
        for (String googlePlaceId : pendingIds) {
            if (googlePlaceId == null || googlePlaceId.isBlank()) {
                continue;
            }
            if (snapshotGoogleIds.contains(googlePlaceId)) {
                continue;
            }
            Place place = dbByGoogleId.get(googlePlaceId);
            if (place == null) {
                unresolvedPending.add(googlePlaceId);
                continue;
            }
            if (isHardExcluded(place)) {
                continue;
            }
            pendingById.putIfAbsent(googlePlaceId, place);
        }
        for (Place place : freshGoogle) {
            addPending(pendingById, snapshotGoogleIds, place);
        }
        List<Place> pending = new ArrayList<>(pendingById.values());
        pending.sort(comparator(center));

        List<Place> afterCursor = new ArrayList<>();
        for (Place place : snapshot) {
            if (isAfter(place, cursor, center, snapshot)) {
                afterCursor.add(place);
            }
        }

        List<Place> page = new ArrayList<>();
        Cursor nextCursor = cursor;
        int snapshotIndex = 0;
        int pendingIndex = 0;
        while (page.size() < pageSize
                && (snapshotIndex < afterCursor.size() || pendingIndex < pending.size())) {
            boolean takeSnapshot =
                    pendingIndex >= pending.size()
                            || (snapshotIndex < afterCursor.size()
                                    && compare(
                                                    afterCursor.get(snapshotIndex),
                                                    pending.get(pendingIndex),
                                                    center)
                                            <= 0);
            if (takeSnapshot) {
                Place place = afterCursor.get(snapshotIndex++);
                page.add(normalizePlace(place));
                nextCursor = cursorOf(place, center);
            } else {
                page.add(normalizePlace(pending.get(pendingIndex++)));
            }
        }

        List<String> stillPending = new ArrayList<>(unresolvedPending);
        for (int index = pendingIndex; index < pending.size(); index++) {
            stillPending.add(pending.get(index).getGooglePlaceId());
        }
        return new PageWindow(page, nextCursor, stillPending);
    }

    private void addPending(
            Map<String, Place> pendingById, Set<String> snapshotGoogleIds, Place place) {
        if (place == null
                || place.getGooglePlaceId() == null
                || place.getGooglePlaceId().isBlank()) {
            return;
        }
        if (isHardExcluded(place)) {
            return;
        }
        if (snapshotGoogleIds.contains(place.getGooglePlaceId())) {
            return;
        }
        pendingById.putIfAbsent(place.getGooglePlaceId(), place);
    }

    private boolean hasSnapshotAfter(List<Place> snapshot, Cursor cursor, Coordinates center) {
        for (Place place : snapshot) {
            if (isAfter(place, cursor, center, snapshot)) {
                return true;
            }
        }
        return false;
    }

    private List<Place> snapshotPlaces(
            List<Place> dbPlaces, long snapshotMaxId, String placeType, Coordinates center) {
        List<Place> snapshot = new ArrayList<>();
        for (Place place : dbPlaces) {
            if (place.getId() == null || place.getId() > snapshotMaxId) {
                continue;
            }
            if (!matchesPlaceType(place, placeType)) {
                continue;
            }
            if (isHardExcluded(place)) {
                continue;
            }
            snapshot.add(place);
        }
        snapshot.sort(comparator(center));
        return snapshot;
    }

    private static long maxPlaceId(List<Place> places) {
        long max = 0L;
        for (Place place : places) {
            if (place.getId() != null && place.getId() > max) {
                max = place.getId();
            }
        }
        return max;
    }

    private static Map<String, Place> indexByGooglePlaceId(List<Place> places) {
        Map<String, Place> indexed = new HashMap<>();
        for (Place place : places) {
            if (place.getGooglePlaceId() != null && !place.getGooglePlaceId().isBlank()) {
                indexed.putIfAbsent(place.getGooglePlaceId(), place);
            }
        }
        return indexed;
    }

    private Comparator<Place> comparator(Coordinates center) {
        return (left, right) -> compare(left, right, center);
    }

    private int compare(Place left, Place right, Coordinates center) {
        if (nearbyRankingEnabled) {
            return rankingComparator()
                    .compare(left, right, place -> distanceKm(place, center), this::hotspotOf);
        }
        int byDistance = Long.compare(distanceCm(left, center), distanceCm(right, center));
        if (byDistance != 0) {
            return byDistance;
        }
        int byId = compareNullableLong(left.getId(), right.getId());
        if (byId != 0) {
            return byId;
        }
        return compareNullableString(left.getGooglePlaceId(), right.getGooglePlaceId());
    }

    private boolean isAfter(Place place, Cursor cursor, Coordinates center, List<Place> snapshot) {
        if (cursor == null) {
            return true;
        }
        if (nearbyRankingEnabled) {
            return isAfterLocalOrder(place, cursor, snapshot);
        }
        int byDistance = Long.compare(distanceCm(place, center), cursor.distanceCm());
        if (byDistance != 0) {
            return byDistance > 0;
        }
        int byId = compareNullableLong(place.getId(), cursor.placeId());
        if (byId != 0) {
            return byId > 0;
        }
        return compareNullableString(place.getGooglePlaceId(), cursor.googlePlaceId()) > 0;
    }

    private boolean isAfterLocalOrder(Place place, Cursor cursor, List<Place> snapshot) {
        boolean seenCursor = false;
        for (Place candidate : snapshot) {
            if (!seenCursor) {
                if (sameCursorPlace(candidate, cursor)) {
                    seenCursor = true;
                }
                continue;
            }
            if (samePlace(candidate, place)) {
                return true;
            }
        }
        return false;
    }

    private static boolean sameCursorPlace(Place place, Cursor cursor) {
        if (cursor.placeId() != null && place.getId() != null) {
            return cursor.placeId().equals(place.getId());
        }
        return compareNullableString(place.getGooglePlaceId(), cursor.googlePlaceId()) == 0;
    }

    private static boolean samePlace(Place left, Place right) {
        if (left.getId() != null && right.getId() != null) {
            return left.getId().equals(right.getId());
        }
        return compareNullableString(left.getGooglePlaceId(), right.getGooglePlaceId()) == 0;
    }

    private LocalRelevanceComparator rankingComparator() {
        return localRelevanceComparator == null
                ? new LocalRelevanceComparator()
                : localRelevanceComparator;
    }

    private double hotspotOf(Place place) {
        if (localScoreSignalsPort == null) {
            return 0d;
        }
        return localScoreSignalsPort.hotspotOf(place.getLocalScoreSignals());
    }

    private double distanceKm(Place place, Coordinates center) {
        return distanceCm(place, center) / 100_000d;
    }

    private Cursor cursorOf(Place place, Coordinates center) {
        return new Cursor(distanceCm(place, center), place.getId(), place.getGooglePlaceId());
    }

    private long distanceCm(Place place, Coordinates center) {
        double kilometers =
                GeoCalculator.haversineKm(
                        center.getLatitude(),
                        center.getLongitude(),
                        place.getLatitude(),
                        place.getLongitude(),
                        earthRadiusKm);
        return Math.round(kilometers * 100_000d);
    }

    private static int compareNullableLong(Long left, Long right) {
        if (left == null && right == null) {
            return 0;
        }
        if (left == null) {
            return 1;
        }
        if (right == null) {
            return -1;
        }
        return Long.compare(left, right);
    }

    private static int compareNullableString(String left, String right) {
        if (left == null && right == null) {
            return 0;
        }
        if (left == null) {
            return 1;
        }
        if (right == null) {
            return -1;
        }
        return left.compareTo(right);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private void pauseMillis(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for Google page token", ex);
        }
    }

    private void persistGooglePlaces(List<Place> places, String placeType) {
        for (Place place : places) {
            if (place != null && place.isPermanentlyClosed()) {
                continue;
            }
            try {
                placePersistService.saveIfAbsent(ensurePlaceType(place, placeType));
            } catch (Exception e) {
                logger.error(
                        "GET NEARBY PLACES SERVICE - Failed to persist place {}: {}",
                        place.getName(),
                        e.getMessage(),
                        e);
            }
        }
    }

    private Place ensurePlaceType(Place place, String placeType) {
        if (placeType == null || placeType.isBlank() || matchesPlaceType(place, placeType)) {
            return place;
        }
        String existing = place.getGoogleTypes();
        String merged =
                existing == null || existing.isBlank() ? placeType : existing + "," + placeType;
        return place.toBuilder().googleTypes(merged).build();
    }

    private boolean isHardExcluded(Place place) {
        return hardExclusionPolicy != null && hardExclusionPolicy.isExcluded(place);
    }

    private boolean matchesPlaceType(Place place, String placeType) {
        if (placeType == null || placeType.isBlank()) {
            return true;
        }
        String types = place.getGoogleTypes();
        if (types == null || types.isBlank()) {
            return false;
        }
        String needle = placeType.trim();
        for (String type : types.split(",")) {
            if (type.trim().equalsIgnoreCase(needle)) {
                return true;
            }
        }
        return false;
    }

    private Place normalizePlace(Place place) {
        return Place.builder()
                .id(place.getId())
                .googlePlaceId(place.getGooglePlaceId())
                .name(place.getName())
                .rating(place.getRating())
                .userRatingsTotal(place.getUserRatingsTotal())
                .address(place.getAddress())
                .city(place.getCity())
                .principalPhoto(place.getPrincipalPhoto())
                .principalPhotoUrl(place.getPrincipalPhotoUrl())
                .latitude(place.getLatitude())
                .longitude(place.getLongitude())
                .googleTypes(place.getGoogleTypes())
                .photos(place.principalPhotos())
                .origin(place.getOrigin())
                .local(place.isLocal())
                .inObservation(place.isInObservation())
                .lastResort(place.isLastResort())
                .localScore(place.getLocalScore())
                .localScoreSignals(place.getLocalScoreSignals())
                .build();
    }

    private record PageWindow(
            List<Place> places, Cursor cursor, List<String> pendingGooglePlaceIds) {}
}
