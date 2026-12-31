package br.voy.domain.service;

import br.voy.domain.entity.Coordinates;
import br.voy.domain.entity.NearbyPlaces;
import br.voy.domain.entity.Place;
import br.voy.domain.ports.GooglePlacesPort;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.usecase.SearchPlacesUseCase;
import br.voy.domain.utils.GeoCalculator;
import br.voy.domain.utils.PaginationTokenEncoder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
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

    @Value("${voy.places.search.min-ratings-for-rank:10}")
    private int minRatingsForRank = 10;

    @Value("${voy.places.search.duplicate-radius-meters:50}")
    private int duplicateRadiusMeters = 50;

    @Autowired GooglePlacesPort googlePlacesPort;

    @Autowired PlaceRepository placeRepository;

    @Autowired PlacePersistService placePersistService;

    @Autowired HardExclusionPolicy hardExclusionPolicy;

    @Autowired SearchDuplicateCollapser searchDuplicateCollapser;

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
        Set<String> shownPlaceIds = new HashSet<>(paginationState.getShownPlaceIds());
        String googleToken = paginationState.getGoogleNextPageToken();

        Set<String> googleTypesFilter = PlaceSearchFilterMapper.toGoogleTypes(types);
        String normalizedOrdination = PlaceSearchOrdination.normalize(ordination);

        Comparator<Place> ordinationComparator = comparatorFor(normalizedOrdination);
        List<Place> matchedDbPlaces =
                eligiblePlaces(
                        placeRepository.findPlacesByNameContaining(placeName),
                        coordinates,
                        googleTypesFilter);
        SearchDuplicateCollapser.Collapse dbCollapse =
                collapser().collapse(matchedDbPlaces, duplicateRadiusMeters);
        List<Place> knownSurvivors = new ArrayList<>(dbCollapse.survivors());
        knownSurvivors.sort(ordinationComparator);

        List<Place> resultPlaces = new ArrayList<>();
        String nextGoogleToken = googleToken;
        SearchDuplicateCollapser.Collapse pageCollapse = dbCollapse;
        List<Place> pageCandidates = knownSurvivors;
        int unseenKnown = unseenCount(dbCollapse, knownSurvivors, shownPlaceIds);
        boolean continuation = nextPageToken != null && !nextPageToken.isBlank();
        if (unseenKnown >= pageSize) {
            fillUnseen(knownSurvivors, dbCollapse, shownPlaceIds, resultPlaces);
        } else {
            if (continuation && unseenKnown > 0) {
                fillUnseen(knownSurvivors, dbCollapse, shownPlaceIds, resultPlaces);
            }
            String googlePlaceType =
                    googleTypesFilter.size() == 1 ? googleTypesFilter.iterator().next() : null;
            NearbyPlaces googleResponse =
                    googlePlacesPort.textSearch(
                            placeName,
                            coordinates,
                            DEFAULT_TEXT_SEARCH_RADIUS_METERS,
                            googlePlaceType,
                            googleToken);
            List<Place> googlePlaces =
                    eligiblePlaces(
                            googleResponse == null ? List.of() : googleResponse.getPlaces(),
                            coordinates,
                            googleTypesFilter);
            List<Place> combined = new ArrayList<>(matchedDbPlaces);
            combined.addAll(googlePlaces);
            pageCollapse = collapser().collapse(combined, duplicateRadiusMeters);
            persistGooglePlaces(googlePlaces, matchedDbPlaces, pageCollapse);
            pageCandidates = new ArrayList<>(pageCollapse.survivors());
            pageCandidates.sort(ordinationComparator);
            if (!(continuation && unseenKnown > 0)) {
                resultPlaces.clear();
                shownPlaceIds.clear();
                shownPlaceIds.addAll(paginationState.getShownPlaceIds());
            }
            fillUnseen(pageCandidates, pageCollapse, shownPlaceIds, resultPlaces);
            nextGoogleToken = googleResponse == null ? null : googleResponse.getNextTokenPage();
        }

        boolean moreUnseen = unseenCount(pageCollapse, pageCandidates, shownPlaceIds) > 0;
        boolean hasGoogleNext = nextGoogleToken != null && !nextGoogleToken.isEmpty();
        boolean fullPage = resultPlaces.size() >= pageSize;
        String nextToken = null;
        if (fullPage || moreUnseen || hasGoogleNext) {
            nextToken =
                    PaginationTokenEncoder.encode(
                            shownPlaceIds.size(),
                            shownPlaceIds,
                            hasGoogleNext ? nextGoogleToken : null);
        }

        logger.info(
                "SEARCH PLACES SERVICE - SEARCH FINISH - results: {}, nextTokenPresent: {}",
                resultPlaces.size(),
                nextToken != null);

        return new NearbyPlaces(resultPlaces, nextToken);
    }

    private void persistGooglePlaces(
            List<Place> googlePlaces,
            List<Place> matchedDbPlaces,
            SearchDuplicateCollapser.Collapse combinedCollapse) {
        Set<String> storedIds = storedGooglePlaceIds(googlePlaces);
        for (Place place : googlePlaces) {
            try {
                if (alreadyStored(place, matchedDbPlaces, storedIds)) {
                    placePersistService.saveIfAbsent(place);
                    continue;
                }
                Place survivor =
                        combinedCollapse.survivorOf(place, collapser(), duplicateRadiusMeters);
                if (survivor != place && !sameListedPlace(survivor, place)) {
                    continue;
                }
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

    private boolean alreadyStored(Place place, List<Place> matchedDbPlaces, Set<String> storedIds) {
        if (place.getGooglePlaceId() == null || place.getGooglePlaceId().isBlank()) {
            return false;
        }
        for (Place dbPlace : matchedDbPlaces) {
            if (place.getGooglePlaceId().equals(dbPlace.getGooglePlaceId())) {
                return true;
            }
        }
        return storedIds.contains(place.getGooglePlaceId());
    }

    private Set<String> storedGooglePlaceIds(List<Place> googlePlaces) {
        List<String> ids = new ArrayList<>();
        for (Place place : googlePlaces) {
            if (place.getGooglePlaceId() != null && !place.getGooglePlaceId().isBlank()) {
                ids.add(place.getGooglePlaceId());
            }
        }
        if (ids.isEmpty()) {
            return Set.of();
        }
        Set<String> stored = new HashSet<>();
        List<Place> found = placeRepository.findPlacesByGooglePlaceIds(ids);
        if (found == null) {
            return stored;
        }
        for (Place place : found) {
            if (place.getGooglePlaceId() != null) {
                stored.add(place.getGooglePlaceId());
            }
        }
        return stored;
    }

    private List<Place> eligiblePlaces(
            List<Place> places, Coordinates coordinates, Set<String> googleTypesFilter) {
        if (places == null || places.isEmpty()) {
            return new ArrayList<>();
        }
        return places.stream()
                .filter(place -> !exclusionPolicy().isExcluded(place))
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
                            (Place place) ->
                                    SearchRatingConfidence.eligible(place, minRatingsForRank)
                                            ? 0
                                            : 1)
                    .thenComparing(
                            place ->
                                    SearchRatingConfidence.eligible(place, minRatingsForRank)
                                            ? place.getRating()
                                            : 0f,
                            Comparator.reverseOrder())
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

    private void fillUnseen(
            List<Place> candidates,
            SearchDuplicateCollapser.Collapse collapse,
            Set<String> shownPlaceIds,
            List<Place> resultPlaces) {
        for (Place place : candidates) {
            if (resultPlaces.size() >= pageSize) {
                break;
            }
            if (groupAlreadyShown(collapse, place, shownPlaceIds)) {
                continue;
            }
            resultPlaces.add(normalizePlace(place));
            markGroupShown(collapse, place, shownPlaceIds);
        }
    }

    private int unseenCount(
            SearchDuplicateCollapser.Collapse collapse,
            List<Place> places,
            Set<String> shownPlaceIds) {
        int unseen = 0;
        for (Place place : places) {
            if (!groupAlreadyShown(collapse, place, shownPlaceIds)) {
                unseen++;
            }
        }
        return unseen;
    }

    private boolean groupAlreadyShown(
            SearchDuplicateCollapser.Collapse collapse, Place place, Set<String> shownPlaceIds) {
        if (place.getGooglePlaceId() != null && shownPlaceIds.contains(place.getGooglePlaceId())) {
            return true;
        }
        for (String memberId : collapse.memberGooglePlaceIds(place)) {
            if (shownPlaceIds.contains(memberId)) {
                return true;
            }
        }
        return false;
    }

    private void markGroupShown(
            SearchDuplicateCollapser.Collapse collapse, Place survivor, Set<String> shownPlaceIds) {
        shownPlaceIds.addAll(collapse.memberGooglePlaceIds(survivor));
        if (survivor.getGooglePlaceId() != null) {
            shownPlaceIds.add(survivor.getGooglePlaceId());
        }
    }

    private boolean sameListedPlace(Place left, Place right) {
        if (left == right) {
            return true;
        }
        if (left.getGooglePlaceId() != null
                && left.getGooglePlaceId().equals(right.getGooglePlaceId())) {
            return true;
        }
        return left.getId() != null && left.getId().equals(right.getId());
    }

    private HardExclusionPolicy exclusionPolicy() {
        return hardExclusionPolicy != null ? hardExclusionPolicy : new HardExclusionPolicy();
    }

    private SearchDuplicateCollapser collapser() {
        return searchDuplicateCollapser != null
                ? searchDuplicateCollapser
                : new SearchDuplicateCollapser();
    }
}
