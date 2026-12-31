package br.voy.domain.service;

import br.voy.domain.entity.NearbyPlaces;
import br.voy.domain.entity.Place;
import br.voy.domain.exception.PlacePageSizeExceededException;
import br.voy.domain.exception.PlaceSearchRangeExceededException;
import br.voy.domain.exception.RecommendedPlacesNotFoundException;
import br.voy.domain.ports.CurrentUserPort;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.repository.UserSavedPlaceRepository;
import br.voy.domain.usecase.GetRecommendedPlacesUseCase;
import br.voy.domain.utils.BoundingBox;
import br.voy.domain.utils.GeoCalculator;
import br.voy.domain.utils.PaginationTokenEncoder;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class GetRecommendedPlacesService implements GetRecommendedPlacesUseCase {

    @Autowired private PlaceRepository placeRepository;

    @Autowired private UserSavedPlaceRepository userSavedPlaceRepository;

    @Autowired private CurrentUserPort currentUserPort;

    @Autowired(required = false)
    private HardExclusionPolicy hardExclusionPolicy = new HardExclusionPolicy();

    @Autowired(required = false)
    private RecommendationSeedPolicy recommendationSeedPolicy;

    @Value("${voy.services.places.initialDefaultBoundingBoxRadiusKM}")
    private double INITIAL_DEFAULT_BOUNDING_BOX_RADIUS_KM;

    @Value("${voy.services.places.incrementalBoundingBoxRadiusKM}")
    private double INCREMENTAL_BOUNDING_BOX_RADIUS_KM;

    @Value("${voy.services.places.maxPlaceSizeList}")
    private long MAX_PLACE_SIZE_LIST;

    @Value("${voy.services.places.limitMaxBoundingBox}")
    private double LIMIT_MAX_BOUNDING_BOX;

    @Value("${voy.services.places.earthRadiusKM}")
    private double EARTH_RADIUS_KM;

    @Value("${voy.services.places.maxPageSize:50}")
    private int MAX_PAGE_SIZE;

    @Override
    public List<Place> getRecommendedPlaces(
            Double userLatitude, Double userLongitude, Double range) {
        List<ScoredPlace> scoredPlaces =
                findActiveRecommendedPlaces(
                        userLatitude, userLongitude, range, (int) MAX_PLACE_SIZE_LIST);

        List<Place> ordered =
                scoredPlaces.stream()
                        .sorted(Comparator.comparingDouble(scored -> scored.distanceKm))
                        .limit(MAX_PLACE_SIZE_LIST)
                        .sorted(rankingThenDistance())
                        .map(scored -> scored.place)
                        .collect(Collectors.toList());
        double radius =
                (range != null && range >= 0) ? range : INITIAL_DEFAULT_BOUNDING_BOX_RADIUS_KM;
        return hydratePagePhotos(finish(ordered, userLatitude, userLongitude, radius));
    }

    @Override
    public NearbyPlaces getRecommendedPlaces(
            Double userLatitude,
            Double userLongitude,
            Double range,
            Integer pageSize,
            String nextPageToken) {
        if (pageSize != null && pageSize > MAX_PAGE_SIZE) {
            throw new PlacePageSizeExceededException(MAX_PAGE_SIZE);
        }

        int effectivePageSize =
                (pageSize != null && pageSize > 0) ? pageSize : (int) MAX_PLACE_SIZE_LIST;
        int offset = decodeOffset(nextPageToken);

        List<ScoredPlace> scoredPlaces =
                findActiveRecommendedPlaces(
                        userLatitude, userLongitude, range, offset + effectivePageSize + 1);

        double seedRadius =
                (range != null && range >= 0) ? range : INITIAL_DEFAULT_BOUNDING_BOX_RADIUS_KM;
        List<Place> orderedPlaces =
                finish(
                        scoredPlaces.stream()
                                .sorted(rankingThenDistance())
                                .map(scored -> scored.place)
                                .collect(Collectors.toList()),
                        userLatitude,
                        userLongitude,
                        seedRadius);

        int totalPlaces = orderedPlaces.size();
        if (offset < 0) {
            offset = 0;
        }
        if (offset > totalPlaces) {
            return new NearbyPlaces(Collections.emptyList(), null);
        }

        int endIndex = Math.min(offset + effectivePageSize, totalPlaces);
        List<Place> paginatedPlaces =
                hydratePagePhotos(new ArrayList<>(orderedPlaces.subList(offset, endIndex)));

        markSavedPlaces(paginatedPlaces);

        String nextToken = endIndex < totalPlaces ? PaginationTokenEncoder.encode(endIndex) : null;
        return new NearbyPlaces(paginatedPlaces, nextToken);
    }

    private List<ScoredPlace> findActiveRecommendedPlaces(
            Double userLatitude, Double userLongitude, Double range, int minimumPlaces) {
        double radius =
                (range != null && range >= 0) ? range : INITIAL_DEFAULT_BOUNDING_BOX_RADIUS_KM;

        if (radius > LIMIT_MAX_BOUNDING_BOX) {
            throw new PlaceSearchRangeExceededException(LIMIT_MAX_BOUNDING_BOX);
        }

        LocalDate today = LocalDate.now();
        double ceiling = expansionCeiling(radius);
        List<ScoredPlace> probed = scoreCandidates(userLatitude, userLongitude, ceiling, today);
        if (probed.isEmpty()) {
            if (!seedEnabled()) {
                throw new RecommendedPlacesNotFoundException();
            }
            return probed;
        }

        List<ScoredPlace> places = probed;
        do {
            places = scoreCandidates(userLatitude, userLongitude, radius, today);
            radius += INCREMENTAL_BOUNDING_BOX_RADIUS_KM;
        } while (places.size() < minimumPlaces && radius <= LIMIT_MAX_BOUNDING_BOX);

        if (places.isEmpty() && !seedEnabled()) {
            throw new RecommendedPlacesNotFoundException();
        }

        return places;
    }

    private double expansionCeiling(double startRadius) {
        double ceiling = startRadius;
        double next = ceiling + INCREMENTAL_BOUNDING_BOX_RADIUS_KM;
        while (next <= LIMIT_MAX_BOUNDING_BOX) {
            ceiling = next;
            next = ceiling + INCREMENTAL_BOUNDING_BOX_RADIUS_KM;
        }
        return ceiling;
    }

    private List<ScoredPlace> scoreCandidates(
            Double userLatitude, Double userLongitude, double radius, LocalDate today) {
        BoundingBox boundingBox =
                GeoCalculator.boundingBox(userLatitude, userLongitude, radius, EARTH_RADIUS_KM);
        List<Place> candidates =
                placeRepository.findActiveRecommendedPlacesWithinBoundingBox(boundingBox, today);
        if (candidates == null || candidates.isEmpty()) {
            return new ArrayList<>();
        }
        return candidates.stream()
                .filter(place -> !isHardExcluded(place))
                .filter(place -> isActiveRecommendation(place, today))
                .map(place -> scorePlace(userLatitude, userLongitude, place, radius))
                .filter(scored -> scored != null)
                .collect(Collectors.toList());
    }

    private List<Place> hydratePagePhotos(List<Place> page) {
        if (page == null || page.isEmpty()) {
            return page;
        }
        List<Long> ids = new ArrayList<>();
        for (Place place : page) {
            if (place.getId() != null) {
                ids.add(place.getId());
            }
        }
        if (ids.isEmpty()) {
            return page;
        }
        Map<Long, Place> byId = new HashMap<>();
        List<Place> loaded = placeRepository.findPlacesByIds(ids);
        if (loaded != null) {
            for (Place place : loaded) {
                if (place != null && place.getId() != null) {
                    byId.put(place.getId(), place);
                }
            }
        }
        List<Place> hydrated = new ArrayList<>();
        for (Place place : page) {
            Place full = byId.get(place.getId());
            if (full == null) {
                hydrated.add(place);
                continue;
            }
            hydrated.add(
                    place.toBuilder()
                            .photos(full.getPhotos())
                            .principalPhoto(full.getPrincipalPhoto())
                            .principalPhotoUrl(full.getPrincipalPhotoUrl())
                            .build());
        }
        return hydrated;
    }

    private boolean seedEnabled() {
        return recommendationSeedPolicy != null && recommendationSeedPolicy.isEnabled();
    }

    private ScoredPlace scorePlace(
            double userLatitude, double userLongitude, Place place, double radius) {
        double distanceKm =
                GeoCalculator.haversineKm(
                        userLatitude,
                        userLongitude,
                        place.getLatitude(),
                        place.getLongitude(),
                        EARTH_RADIUS_KM);
        if (distanceKm > radius) {
            return null;
        }
        place.setDistanceFromUserLocation(GeoCalculator.formatDistanceKm(distanceKm));
        return new ScoredPlace(place, distanceKm, place.getRanking());
    }

    private boolean isHardExcluded(Place place) {
        return hardExclusionPolicy != null && hardExclusionPolicy.isExcluded(place);
    }

    private List<Place> finish(
            List<Place> places, Double latitude, Double longitude, double radiusKm) {
        if (!seedEnabled()) {
            return places;
        }
        List<Place> tagged = new ArrayList<>();
        for (Place place : places) {
            tagged.add(place.toBuilder().recommendationType("SPONSORED").build());
        }
        int radiusMeters = (int) Math.round(radiusKm * 1000d);
        tagged.addAll(recommendationSeedPolicy.select(places, latitude, longitude, radiusMeters));
        if (tagged.isEmpty()) {
            throw new RecommendedPlacesNotFoundException();
        }
        return tagged;
    }

    private boolean isActiveRecommendation(Place place, LocalDate today) {
        if (!place.isStatus() || place.getEndRecommendation() == null) {
            return false;
        }
        if (place.getEndRecommendation().isBefore(today)) {
            return false;
        }
        return place.getStartRecommendation() == null
                || !place.getStartRecommendation().isAfter(today);
    }

    private void markSavedPlaces(List<Place> places) {
        Long currentUserId = currentUserPort.getCurrentUserId();
        if (currentUserId == null || places.isEmpty()) {
            return;
        }

        Set<Long> savedPlaceIds = userSavedPlaceRepository.findSavedPlaceIdsByUser(currentUserId);
        for (Place place : places) {
            place.setIsSaved(savedPlaceIds.contains(place.getId()));
        }
    }

    private int decodeOffset(String nextPageToken) {
        try {
            return PaginationTokenEncoder.decode(nextPageToken).getOffset();
        } catch (IllegalArgumentException e) {
            return 0;
        }
    }

    private Comparator<ScoredPlace> rankingThenDistance() {
        return Comparator.comparing(
                        (ScoredPlace scored) -> scored.ranking,
                        Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparingDouble(scored -> scored.distanceKm);
    }

    private static final class ScoredPlace {
        private final Place place;
        private final double distanceKm;
        private final Integer ranking;

        private ScoredPlace(Place place, double distanceKm, Integer ranking) {
            this.place = place;
            this.distanceKm = distanceKm;
            this.ranking = ranking;
        }
    }
}
