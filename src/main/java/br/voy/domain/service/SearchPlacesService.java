package br.voy.domain.service;

import br.voy.domain.entity.Coordinates;
import br.voy.domain.entity.NearbyPlaces;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlacePhoto;
import br.voy.domain.ports.GooglePlacesPort;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.usecase.SearchPlacesUseCase;
import br.voy.domain.utils.GeoCalculator;
import br.voy.domain.utils.PaginationTokenEncoder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class SearchPlacesService implements SearchPlacesUseCase {

    private static final int DEFAULT_TEXT_SEARCH_RADIUS_METERS = 5000;
    private static final double SEARCH_RADIUS_KM = DEFAULT_TEXT_SEARCH_RADIUS_METERS / 1000.0;

    private final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Value("${voy.services.places.nearbyPageSize:20}")
    private int pageSize;

    @Value("${voy.services.places.earthRadiusKM:6371.0}")
    private double earthRadiusKm;

    @Value("${voy.places.search.photo-budget-ms:5000}")
    private long photoBudgetMs;

    @Autowired GooglePlacesPort googlePlacesPort;

    @Autowired PlaceRepository placeRepository;

    @Autowired PlacePersistService placePersistService;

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

        PaginationTokenEncoder.PaginationState paginationState = decodePagination(nextPageToken);
        int offset = paginationState.getOffset();
        Set<String> shownPlaceIds = new HashSet<>(paginationState.getShownPlaceIds());
        String googleToken = paginationState.getGoogleNextPageToken();

        Set<String> googleTypesFilter = PlaceSearchFilterMapper.toGoogleTypes(types);
        String normalizedOrdination = PlaceSearchOrdination.normalize(ordination);

        Comparator<Place> ordinationComparator = comparatorFor(normalizedOrdination);
        List<Place> matchedDbPlaces =
                eligiblePlaces(
                        localMatches(placeName, coordinates), coordinates, googleTypesFilter);
        matchedDbPlaces.sort(ordinationComparator);

        List<Place> resultPlaces = new ArrayList<>();
        int consumedFromDb = 0;

        for (int i = offset; i < matchedDbPlaces.size() && resultPlaces.size() < pageSize; i++) {
            Place place = matchedDbPlaces.get(i);
            consumedFromDb++;
            if (shownPlaceIds.contains(place.getGooglePlaceId())) {
                continue;
            }
            resultPlaces.add(normalizePlace(place));
            shownPlaceIds.add(place.getGooglePlaceId());
        }

        int nextOffset = offset + consumedFromDb;
        boolean moreUnseenInDb = false;
        for (int i = nextOffset; i < matchedDbPlaces.size(); i++) {
            if (!shownPlaceIds.contains(matchedDbPlaces.get(i).getGooglePlaceId())) {
                moreUnseenInDb = true;
                break;
            }
        }

        NearbyPlaces googleResponse = null;
        List<Place> googlePlaces = List.of();
        if (resultPlaces.size() < pageSize) {
            String googlePlaceType =
                    googleTypesFilter.size() == 1 ? googleTypesFilter.iterator().next() : null;
            googleResponse =
                    googlePlacesPort.textSearchWithoutPhotos(
                            placeName,
                            coordinates,
                            DEFAULT_TEXT_SEARCH_RADIUS_METERS,
                            googlePlaceType,
                            googleToken);

            googlePlaces =
                    eligiblePlaces(googleResponse.getPlaces(), coordinates, googleTypesFilter);

            if (!googlePlaces.isEmpty()) {
                persistGooglePlaces(googlePlaces);
                googlePlaces = reloadGooglePlaces(googlePlaces, coordinates);
            }

            for (Place place : googlePlaces) {
                if (resultPlaces.size() >= pageSize) {
                    break;
                }
                if (shownPlaceIds.contains(place.getGooglePlaceId())) {
                    continue;
                }
                resultPlaces.add(normalizePlace(place));
                shownPlaceIds.add(place.getGooglePlaceId());
            }

            googleToken = googleResponse.getNextTokenPage();
        }

        resultPlaces.sort(ordinationComparator);
        resultPlaces = attachPagePhotos(resultPlaces);

        boolean moreUnseenGoogle =
                googlePlaces.stream()
                        .anyMatch(place -> !shownPlaceIds.contains(place.getGooglePlaceId()));

        boolean hasGoogleNext = googleToken != null && !googleToken.isEmpty();
        boolean fullPage = resultPlaces.size() >= pageSize;
        String nextToken = null;
        if (fullPage || moreUnseenInDb || moreUnseenGoogle || hasGoogleNext) {
            nextToken =
                    PaginationTokenEncoder.encode(
                            nextOffset, shownPlaceIds, hasGoogleNext ? googleToken : null);
        }

        logger.info(
                "SEARCH PLACES SERVICE - SEARCH FINISH - results: {}, nextTokenPresent: {}",
                resultPlaces.size(),
                nextToken != null);

        return new NearbyPlaces(resultPlaces, nextToken);
    }

    private List<Place> localMatches(String placeName, Coordinates coordinates) {
        Map<String, Place> unique = new LinkedHashMap<>();
        addUnique(unique, placeRepository.findPlacesByNameContaining(placeName));
        Set<String> queryTypes = PlaceSearchFilterMapper.queryGoogleTypes(placeName);
        if (!queryTypes.isEmpty()) {
            List<Place> nearby =
                    placeRepository.findNearbyPlacesByCoordinates(
                            coordinates.getLatitude(),
                            coordinates.getLongitude(),
                            DEFAULT_TEXT_SEARCH_RADIUS_METERS);
            if (nearby != null) {
                for (Place place : nearby) {
                    if (matchesAnyGoogleType(place, queryTypes)) {
                        addUnique(unique, List.of(place));
                    }
                }
            }
        }
        return new ArrayList<>(unique.values());
    }

    private void addUnique(Map<String, Place> unique, List<Place> places) {
        if (places == null) {
            return;
        }
        for (Place place : places) {
            if (place == null) {
                continue;
            }
            unique.putIfAbsent(dedupKey(place), place);
        }
    }

    private String dedupKey(Place place) {
        if (place.getGooglePlaceId() != null && !place.getGooglePlaceId().isBlank()) {
            return place.getGooglePlaceId();
        }
        if (place.getId() != null) {
            return "id:" + place.getId();
        }
        return "row:" + System.identityHashCode(place);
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

    private List<Place> reloadGooglePlaces(List<Place> googlePlaces, Coordinates coordinates) {
        List<String> googlePlaceIds = new ArrayList<>();
        for (Place place : googlePlaces) {
            if (place.getGooglePlaceId() != null && !place.getGooglePlaceId().isBlank()) {
                googlePlaceIds.add(place.getGooglePlaceId());
            }
        }
        if (googlePlaceIds.isEmpty()) {
            return googlePlaces;
        }
        List<Place> stored = placeRepository.findPlacesByGooglePlaceIds(googlePlaceIds);
        if (stored == null || stored.isEmpty()) {
            return googlePlaces;
        }
        Map<String, Place> byGoogleId = new HashMap<>();
        for (Place place : stored) {
            if (place != null
                    && place.getGooglePlaceId() != null
                    && !place.getGooglePlaceId().isBlank()) {
                byGoogleId.putIfAbsent(place.getGooglePlaceId(), place);
            }
        }
        List<Place> reloaded = new ArrayList<>();
        for (Place place : googlePlaces) {
            Place storedPlace =
                    place.getGooglePlaceId() == null
                            ? null
                            : byGoogleId.get(place.getGooglePlaceId());
            reloaded.add(withDistance(storedPlace == null ? place : storedPlace, coordinates));
        }
        return reloaded;
    }

    private List<Place> attachPagePhotos(List<Place> page) {
        if (page == null || page.isEmpty()) {
            return page;
        }
        long deadline = System.currentTimeMillis() + Math.max(photoBudgetMs, 0);
        List<Place> pictured = new ArrayList<>();
        for (Place place : page) {
            pictured.add(attachPhoto(place, deadline));
        }
        return pictured;
    }

    private Place attachPhoto(Place place, long deadline) {
        Place current = withStoredPhoto(place);
        if (hasBanner(current)) {
            return normalizePlace(current);
        }
        if (System.currentTimeMillis() >= deadline) {
            return normalizePlace(current);
        }
        if (current.getPrincipalPhoto() == null || current.getPrincipalPhoto().isBlank()) {
            return normalizePlace(current);
        }
        try {
            PlacePhoto photo = googlePlacesPort.fetchListPhoto(current.getPrincipalPhoto());
            if (photo == null
                    || photo.getImageBase64() == null
                    || photo.getImageBase64().isBlank()) {
                return normalizePlace(current);
            }
            storePhoto(current.getId(), photo);
            return normalizePlace(current.toBuilder().photos(List.of(photo)).build());
        } catch (RuntimeException ex) {
            logger.warn("SEARCH PLACES SERVICE - list photo skipped: {}", ex.getMessage());
            return normalizePlace(current);
        }
    }

    private Place withStoredPhoto(Place place) {
        if (place == null || hasBanner(place) || place.getId() == null) {
            return place;
        }
        var photos = placeRepository.findAllPlacePhotoById(place.getId());
        if (photos == null || photos.isEmpty() || photos.get() == null || photos.get().isEmpty()) {
            return place;
        }
        return place.toBuilder().photos(photos.get()).build();
    }

    private void storePhoto(Long placeId, PlacePhoto photo) {
        if (placeId == null || photo == null) {
            return;
        }
        if (alreadyStored(placeId, photo.getPhotoReference())) {
            return;
        }
        placeRepository.savePlacePhoto(placeId, photo);
    }

    private boolean alreadyStored(Long placeId, String photoReference) {
        if (photoReference == null || photoReference.isBlank()) {
            return false;
        }
        var photos = placeRepository.findAllPlacePhotoById(placeId);
        if (photos == null || photos.isEmpty() || photos.get() == null) {
            return false;
        }
        for (PlacePhoto stored : photos.get()) {
            if (stored != null && photoReference.equals(stored.getPhotoReference())) {
                return true;
            }
        }
        return false;
    }

    private boolean hasBanner(Place place) {
        if (place == null) {
            return false;
        }
        String banner = place.principalPhotoBase64();
        return banner != null && !banner.isBlank();
    }

    private List<Place> eligiblePlaces(
            List<Place> places, Coordinates coordinates, Set<String> googleTypesFilter) {
        if (places == null || places.isEmpty()) {
            return new ArrayList<>();
        }
        return places.stream()
                .filter(place -> matchesAnyGoogleType(place, googleTypesFilter))
                .map(place -> withDistance(place, coordinates))
                .filter(this::withinSearchRadius)
                .collect(Collectors.toList());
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
        if (PlaceSearchOrdination.MOST_RATED.equals(ordination)) {
            return Comparator.comparing(
                            Place::getRating, Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparing(this::distanceKmValue);
        }
        if (PlaceSearchOrdination.MOST_COMMENTED.equals(ordination)) {
            return Comparator.comparing(
                            Place::getUserRatingsTotal,
                            Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparing(this::distanceKmValue);
        }
        return Comparator.comparingDouble(this::distanceKmValue);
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

    private PaginationTokenEncoder.PaginationState decodePagination(String nextPageToken) {
        try {
            return nextPageToken != null && !nextPageToken.isEmpty()
                    ? PaginationTokenEncoder.decode(nextPageToken)
                    : new PaginationTokenEncoder.PaginationState(0, new HashSet<>(), null);
        } catch (IllegalArgumentException e) {
            logger.warn(
                    "SEARCH PLACES SERVICE - Invalid token, treating as first page: {}",
                    e.getMessage());
            return new PaginationTokenEncoder.PaginationState(0, new HashSet<>(), null);
        }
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
}
