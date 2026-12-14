package br.voy.domain.service;

import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceOrigin;
import br.voy.domain.repository.PlaceRepository;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PlacePersistService {

    @Autowired private PlaceRepository placeRepository;

    @Autowired(required = false)
    private DestinationAssignment destinationAssignment;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void saveIfAbsent(Place place) {
        var existingPlace = placeRepository.findPlaceByGooglePlaceId(place.getGooglePlaceId());

        if (existingPlace.isPresent()) {
            return;
        }

        boolean needsDefaults =
                place.getContact() == null
                        || place.getContact().isEmpty()
                        || place.getDistanceOfLocal() == null;

        if (needsDefaults) {
            place =
                    Place.builder()
                            .id(place.getId())
                            .googlePlaceId(place.getGooglePlaceId())
                            .name(place.getName())
                            .about(place.getAbout() != null ? place.getAbout() : "")
                            .contact(
                                    place.getContact() != null && !place.getContact().isEmpty()
                                            ? place.getContact()
                                            : "")
                            .address(place.getAddress() != null ? place.getAddress() : "")
                            .city(place.getCity())
                            .rating(place.getRating() != null ? place.getRating() : 0.0f)
                            .userRatingsTotal(
                                    place.getUserRatingsTotal() != null
                                            ? place.getUserRatingsTotal()
                                            : 0)
                            .principalPhoto(
                                    place.getPrincipalPhoto() != null
                                            ? place.getPrincipalPhoto()
                                            : "")
                            .principalPhotoUrl(place.getPrincipalPhotoUrl())
                            .googleTypes(place.getGoogleTypes())
                            .status(place.isStatus())
                            .ranking(place.getRanking())
                            .startRecommendation(place.getStartRecommendation())
                            .endRecommendation(place.getEndRecommendation())
                            .createdAt(place.getCreatedAt())
                            .lastCancel(place.getLastCancel())
                            .distanceOfLocal(
                                    place.getDistanceOfLocal() != null
                                            ? place.getDistanceOfLocal()
                                            : 0.0f)
                            .latitude(place.getLatitude())
                            .longitude(place.getLongitude())
                            .photos(place.getPhotos())
                            .build();
        }

        if (place.getAddress() == null) {
            place = place.toBuilder().address("").build();
        }
        placeRepository.savePlace(assignDestination(place));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Place upsertPreservingOrigin(Place incoming) {
        Optional<Place> existing = Optional.empty();
        if (incoming.getId() != null) {
            existing = placeRepository.findPlaceById(incoming.getId());
        }
        if (existing.isEmpty() && incoming.getGooglePlaceId() != null) {
            existing = placeRepository.findPlaceByGooglePlaceId(incoming.getGooglePlaceId());
        }
        if (existing.isPresent()) {
            Place current = existing.get();
            PlaceOrigin origin =
                    current.getOrigin() != null ? current.getOrigin() : incoming.getOrigin();
            Place updated =
                    current.toBuilder()
                            .name(firstText(incoming.getName(), current.getName()))
                            .latitude(incoming.getLatitude())
                            .longitude(incoming.getLongitude())
                            .rating(
                                    incoming.getRating() != null
                                            ? incoming.getRating()
                                            : current.getRating())
                            .userRatingsTotal(
                                    incoming.getUserRatingsTotal() != null
                                            ? incoming.getUserRatingsTotal()
                                            : current.getUserRatingsTotal())
                            .address(storedAddress(incoming.getAddress(), current.getAddress()))
                            .destinationId(
                                    incoming.getDestinationId() != null
                                            ? incoming.getDestinationId()
                                            : current.getDestinationId())
                            .googlePlaceId(
                                    firstText(
                                            incoming.getGooglePlaceId(),
                                            current.getGooglePlaceId()))
                            .googleSyncedAt(
                                    incoming.getGoogleSyncedAt() != null
                                            ? incoming.getGoogleSyncedAt()
                                            : current.getGoogleSyncedAt())
                            .googleExpiresAt(
                                    incoming.getGoogleExpiresAt() != null
                                            ? incoming.getGoogleExpiresAt()
                                            : current.getGoogleExpiresAt())
                            .expiresAt(
                                    incoming.getExpiresAt() != null
                                            ? incoming.getExpiresAt()
                                            : current.getExpiresAt())
                            .origin(origin)
                            .build();
            return placeRepository.savePlace(updated);
        }
        Place created =
                incoming.toBuilder()
                        .origin(
                                incoming.getOrigin() == null
                                        ? PlaceOrigin.GOOGLE
                                        : incoming.getOrigin())
                        .address(PlaceRowDefaults.address(incoming.getAddress()))
                        .build();
        return placeRepository.savePlace(assignDestination(created));
    }

    private Place assignDestination(Place place) {
        if (destinationAssignment == null || place.getDestinationId() != null) {
            return place;
        }
        return destinationAssignment.assign(place);
    }

    private static String storedAddress(String incoming, String current) {
        String chosen = firstText(incoming, current);
        return PlaceRowDefaults.address(chosen);
    }

    private static String firstText(String preferred, String fallback) {
        if (preferred != null && !preferred.isBlank()) {
            return preferred;
        }
        return fallback;
    }
}
