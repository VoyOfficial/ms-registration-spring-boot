package br.voy.domain.service;

import br.voy.domain.entity.Coordinates;
import br.voy.domain.entity.NearbyPlaces;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlacePhoto;
import br.voy.domain.entity.SearchSnapshot;
import br.voy.domain.exception.InvalidPaginationTokenException;
import br.voy.domain.exception.googlePlaces.NearbyPlaceInvalidRequestApiClientException;
import br.voy.domain.ports.GooglePlacesPort;
import br.voy.domain.ports.SearchSnapshotPort;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.usecase.SearchPlacesUseCase;
import br.voy.domain.utils.GeoCalculator;
import br.voy.domain.utils.SearchPaginationToken;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.LongConsumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class SearchPlacesService implements SearchPlacesUseCase {

    private static final int DEFAULT_TEXT_SEARCH_RADIUS_METERS = 5000;
    private static final double SEARCH_RADIUS_KM = DEFAULT_TEXT_SEARCH_RADIUS_METERS / 1000.0;
    private static final int MAX_TEXT_SEARCH_PAGES = 3;
    static final long[] GOOGLE_PAGE_TOKEN_RETRY_DELAYS_MILLIS = {2_000L, 2_000L};

    private final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Value("${voy.services.places.nearbyPageSize:20}")
    private int pageSize;

    @Value("${voy.services.places.earthRadiusKM:6371.0}")
    private double earthRadiusKm;

    @Value("${voy.security.pagination.ttl-seconds:1800}")
    private long paginationTtlSeconds = 1800;

    LongConsumer retryPause = this::pauseMillis;

    @Autowired GooglePlacesPort googlePlacesPort;

    @Autowired PlaceRepository placeRepository;

    @Autowired PlacePersistService placePersistService;

    @Autowired SearchSnapshotPort searchSnapshotPort;

    @Override
    public NearbyPlaces searchPlaces(
            String placeName,
            Coordinates coordinates,
            List<String> types,
            String ordination,
            String nextPageToken) {

        logger.info(
                "SEARCH PLACES SERVICE - SEARCH START - place: {}, coordinates: {}, types: {}, ordination: {}, nextPageToken: {}",
                placeName,
                coordinates,
                types,
                ordination,
                nextPageToken);

        SearchPaginationToken.QueryBinding binding =
                SearchPaginationToken.bindingOf(
                        placeName,
                        coordinates.getLatitude(),
                        coordinates.getLongitude(),
                        types,
                        PlaceSearchOrdination.normalize(ordination));

        if (nextPageToken != null && !nextPageToken.isBlank()) {
            return continueSearch(
                    placeName, coordinates, types, ordination, nextPageToken, binding);
        }
        return firstPage(placeName, coordinates, types, ordination, binding);
    }

    private NearbyPlaces firstPage(
            String placeName,
            Coordinates coordinates,
            List<String> types,
            String ordination,
            SearchPaginationToken.QueryBinding binding) {
        Set<String> googleTypesFilter = PlaceSearchFilterMapper.toGoogleTypes(types);
        String normalizedOrdination = PlaceSearchOrdination.normalize(ordination);
        Comparator<Place> ordinationComparator = comparatorFor(normalizedOrdination);

        List<Place> localPlaces =
                eligiblePlaces(
                        placeRepository.findPlacesByNameContaining(placeName),
                        coordinates,
                        googleTypesFilter);
        List<Place> ranked = new ArrayList<>();
        for (Place place : localPlaces) {
            if (place.getId() != null) {
                ranked.add(normalizePlace(place));
            }
        }
        if (localPlaces.size() < pageSize) {
            ranked.addAll(
                    resolveGoogleHits(
                            collectGooglePlaces(
                                    placeName, coordinates, googleTypesFilter, localPlaces),
                            coordinates));
        }
        ranked.sort(ordinationComparator);

        List<Place> page = slice(ranked, 0);
        attachPagePhotos(page);

        String nextToken = null;
        if (ranked.size() > pageSize) {
            List<Long> frozen = new ArrayList<>();
            for (Place place : ranked) {
                frozen.add(place.getId());
            }
            long expiresAt = System.currentTimeMillis() + paginationTtlSeconds * 1000L;
            Optional<String> snapshotKey = searchSnapshotPort.put(frozen, expiresAt);
            if (snapshotKey.isPresent()) {
                nextToken =
                        SearchPaginationToken.encode(
                                new SearchPaginationToken.State(
                                        binding, page.size(), snapshotKey.get(), expiresAt));
            }
        }

        logger.info(
                "SEARCH PLACES SERVICE - SEARCH FINISH - results: {}, nextTokenPresent: {}",
                page.size(),
                nextToken != null);

        return new NearbyPlaces(page, nextToken);
    }

    private NearbyPlaces continueSearch(
            String placeName,
            Coordinates coordinates,
            List<String> types,
            String ordination,
            String nextPageToken,
            SearchPaginationToken.QueryBinding binding) {
        SearchPaginationToken.State state;
        try {
            state = SearchPaginationToken.decode(nextPageToken, System.currentTimeMillis());
        } catch (InvalidPaginationTokenException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw new InvalidPaginationTokenException("malformed");
        }
        if (!binding.equals(state.binding())) {
            throw new InvalidPaginationTokenException("search changed");
        }
        SearchSnapshot snapshot =
                searchSnapshotPort
                        .get(state.snapshotKey(), System.currentTimeMillis())
                        .orElseThrow(() -> new InvalidPaginationTokenException("missing snapshot"));
        List<Long> frozen = snapshot.getPlaceIds() == null ? List.of() : snapshot.getPlaceIds();
        int offset = state.offset();
        if (offset > frozen.size()) {
            offset = frozen.size();
        }
        int end = Math.min(offset + pageSize, frozen.size());
        List<Long> sliceIds = frozen.subList(offset, end);
        Map<Long, Place> byId = new HashMap<>();
        if (!sliceIds.isEmpty()) {
            for (Place place : placeRepository.findPlacesByIds(sliceIds)) {
                if (place.getId() != null) {
                    byId.put(place.getId(), place);
                }
            }
        }
        List<Place> page = new ArrayList<>();
        for (Long id : sliceIds) {
            Place place = byId.get(id);
            if (place == null) {
                continue;
            }
            page.add(normalizePlace(withDistance(place, coordinates)));
        }
        attachPagePhotos(page);
        String nextToken = null;
        if (end < frozen.size()) {
            nextToken =
                    SearchPaginationToken.encode(
                            new SearchPaginationToken.State(
                                    binding,
                                    end,
                                    snapshot.getId(),
                                    snapshot.getExpiresAtEpochMillis()));
        }
        logger.info(
                "SEARCH PLACES SERVICE - SEARCH FINISH - results: {}, nextTokenPresent: {}",
                page.size(),
                nextToken != null);
        return new NearbyPlaces(page, nextToken);
    }

    private List<Place> collectGooglePlaces(
            String placeName,
            Coordinates coordinates,
            Set<String> googleTypesFilter,
            List<Place> localPlaces) {
        Set<String> seen = new HashSet<>();
        for (Place place : localPlaces) {
            if (place.getGooglePlaceId() != null) {
                seen.add(place.getGooglePlaceId());
            }
        }
        String googlePlaceType =
                googleTypesFilter.size() == 1 ? googleTypesFilter.iterator().next() : null;
        String googleToken = null;
        List<Place> collected = new ArrayList<>();
        for (int page = 0; page < MAX_TEXT_SEARCH_PAGES; page++) {
            NearbyPlaces googleResponse =
                    fetchGoogle(placeName, coordinates, googlePlaceType, googleToken);
            List<Place> googlePlaces =
                    eligiblePlaces(googleResponse.getPlaces(), coordinates, googleTypesFilter);
            if (!googlePlaces.isEmpty()) {
                persistGooglePlaces(googlePlaces);
            }
            for (Place place : googlePlaces) {
                if (place.getGooglePlaceId() == null
                        || place.getGooglePlaceId().isBlank()
                        || !seen.add(place.getGooglePlaceId())) {
                    continue;
                }
                collected.add(place);
            }
            googleToken = blankToNull(googleResponse.getNextTokenPage());
            if (googleToken == null) {
                break;
            }
        }
        return collected;
    }

    private NearbyPlaces fetchGoogle(
            String placeName, Coordinates coordinates, String googlePlaceType, String googleToken) {
        String pageToken = blankToNull(googleToken);
        int attempts = pageToken == null ? 1 : GOOGLE_PAGE_TOKEN_RETRY_DELAYS_MILLIS.length + 1;
        for (int attempt = 1; attempt <= attempts; attempt++) {
            try {
                return googlePlacesPort.textSearchWithoutPhotos(
                        placeName,
                        coordinates,
                        DEFAULT_TEXT_SEARCH_RADIUS_METERS,
                        googlePlaceType,
                        pageToken);
            } catch (NearbyPlaceInvalidRequestApiClientException ex) {
                if (attempt == attempts) {
                    throw ex;
                }
                long delay = GOOGLE_PAGE_TOKEN_RETRY_DELAYS_MILLIS[attempt - 1];
                logger.info(
                        "SEARCH PLACES SERVICE - Google page token not ready, retrying in {} ms (attempt {})",
                        delay,
                        attempt);
                retryPause.accept(delay);
            }
        }
        throw new IllegalStateException("Google text search page retry ended without a result");
    }

    private List<Place> resolveGoogleHits(List<Place> googleHits, Coordinates coordinates) {
        List<String> googlePlaceIds = new ArrayList<>();
        for (Place place : googleHits) {
            if (place.getGooglePlaceId() != null && !place.getGooglePlaceId().isBlank()) {
                googlePlaceIds.add(place.getGooglePlaceId());
            }
        }
        if (googlePlaceIds.isEmpty()) {
            return List.of();
        }
        Map<String, Place> storedByGoogleId = new HashMap<>();
        for (Place stored : placeRepository.findPlacesByGooglePlaceIds(googlePlaceIds)) {
            if (stored.getGooglePlaceId() != null && stored.getId() != null) {
                storedByGoogleId.putIfAbsent(stored.getGooglePlaceId(), stored);
            }
        }
        List<Place> resolved = new ArrayList<>();
        for (Place hit : googleHits) {
            Place stored = storedByGoogleId.get(hit.getGooglePlaceId());
            if (stored == null) {
                continue;
            }
            resolved.add(normalizePlace(withDistance(stored, coordinates)));
        }
        return resolved;
    }

    private List<Place> slice(List<Place> ranked, int offset) {
        int end = Math.min(offset + pageSize, ranked.size());
        if (offset >= ranked.size()) {
            return new ArrayList<>();
        }
        List<Place> page = new ArrayList<>();
        for (int i = offset; i < end; i++) {
            page.add(ranked.get(i));
        }
        return page;
    }

    private void attachPagePhotos(List<Place> page) {
        for (int i = 0; i < page.size(); i++) {
            page.set(i, withListPhoto(page.get(i)));
        }
    }

    private Place withListPhoto(Place place) {
        if (place.principalPhotoBase64() != null && !place.principalPhotoBase64().isBlank()) {
            return place;
        }
        if (place.getPrincipalPhoto() == null || place.getPrincipalPhoto().isBlank()) {
            return place;
        }
        PlacePhoto photo = googlePlacesPort.fetchListPhoto(place.getPrincipalPhoto());
        if (photo == null) {
            return place;
        }
        return place.toBuilder().photos(List.of(photo)).build();
    }

    private void persistGooglePlaces(List<Place> places) {
        for (Place place : places) {
            try {
                placePersistService.saveIfAbsent(place);
            } catch (Exception e) {
                logger.error(
                        "SEARCH PLACES SERVICE - Failed to persist place {}: {}",
                        place.getName(),
                        e.getMessage(),
                        e);
            }
        }
    }

    private List<Place> eligiblePlaces(
            List<Place> places, Coordinates coordinates, Set<String> googleTypesFilter) {
        if (places == null || places.isEmpty()) {
            return new ArrayList<>();
        }
        Map<String, Place> unique = new LinkedHashMap<>();
        List<Place> withoutGoogleId = new ArrayList<>();
        for (Place place : places) {
            if (!matchesAnyGoogleType(place, googleTypesFilter)) {
                continue;
            }
            Place withDistance = withDistance(place, coordinates);
            if (!withinSearchRadius(withDistance)) {
                continue;
            }
            if (place.getGooglePlaceId() == null || place.getGooglePlaceId().isBlank()) {
                withoutGoogleId.add(withDistance);
                continue;
            }
            unique.putIfAbsent(place.getGooglePlaceId(), withDistance);
        }
        List<Place> eligible = new ArrayList<>(unique.values());
        eligible.addAll(withoutGoogleId);
        return eligible;
    }

    private boolean withinSearchRadius(Place place) {
        return distanceKmValue(place) <= SEARCH_RADIUS_KM;
    }

    private Place withDistance(Place place, Coordinates coordinates) {
        double distanceKm =
                GeoCalculator.haversineKm(
                        coordinates.getLatitude(),
                        coordinates.getLongitude(),
                        place.getLatitude(),
                        place.getLongitude(),
                        earthRadiusKm);
        place.setDistanceFromUserLocation(GeoCalculator.formatDistanceKm(distanceKm));
        return place;
    }

    private Comparator<Place> comparatorFor(String ordination) {
        Comparator<Place> primary;
        if (PlaceSearchOrdination.MOST_RATED.equals(ordination)) {
            primary =
                    Comparator.comparing(
                            Place::getRating, Comparator.nullsLast(Comparator.reverseOrder()));
        } else if (PlaceSearchOrdination.MOST_COMMENTED.equals(ordination)) {
            primary =
                    Comparator.comparing(
                            Place::getUserRatingsTotal,
                            Comparator.nullsLast(Comparator.reverseOrder()));
        } else {
            primary = Comparator.comparingDouble(this::distanceKmValue);
        }
        return primary.thenComparingDouble(this::distanceKmValue)
                .thenComparing(Place::getId, Comparator.nullsLast(Long::compareTo))
                .thenComparing(Place::getGooglePlaceId, Comparator.nullsLast(String::compareTo));
    }

    private double distanceKmValue(Place place) {
        String formatted = place.getDistanceFromUserLocation();
        if (formatted == null || formatted.isBlank()) {
            return Double.MAX_VALUE;
        }
        try {
            return Double.parseDouble(formatted.replace(" km", "").trim());
        } catch (NumberFormatException ex) {
            return Double.MAX_VALUE;
        }
    }

    private boolean matchesAnyGoogleType(Place place, Set<String> googleTypesFilter) {
        if (googleTypesFilter == null || googleTypesFilter.isEmpty()) {
            return true;
        }
        String types = place.getGoogleTypes();
        if (types == null || types.isBlank()) {
            return false;
        }
        for (String type : types.split(",")) {
            if (googleTypesFilter.contains(type.trim().toLowerCase())
                    || googleTypesFilter.stream()
                            .anyMatch(filter -> filter.equalsIgnoreCase(type.trim()))) {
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
                .distanceFromUserLocation(place.getDistanceFromUserLocation())
                .photos(place.principalPhotos())
                .build();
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
}
