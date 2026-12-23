package br.voy.domain.service;

import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceDetails;
import br.voy.domain.entity.PlaceOrigin;
import br.voy.domain.ports.GooglePlacesPort;
import br.voy.domain.repository.PlaceRepository;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class PlaceEnrichmentService {

    @Autowired private PlaceRepository placeRepository;
    @Autowired private PlacePersistService placePersistService;
    @Autowired private GooglePlacesPort googlePlacesPort;

    @Autowired
    public PlaceEnrichmentService() {}

    PlaceEnrichmentService(
            PlaceRepository placeRepository,
            PlacePersistService placePersistService,
            GooglePlacesPort googlePlacesPort) {
        this.placeRepository = placeRepository;
        this.placePersistService = placePersistService;
        this.googlePlacesPort = googlePlacesPort;
    }

    public Place applyGoogleDetails(Place existing, PlaceDetails details) {
        Place incoming =
                existing.toBuilder()
                        .name(details.getName() != null ? details.getName() : existing.getName())
                        .latitude(
                                details.getLatitude() != null
                                        ? details.getLatitude()
                                        : existing.getLatitude())
                        .longitude(
                                details.getLongitude() != null
                                        ? details.getLongitude()
                                        : existing.getLongitude())
                        .rating(details.getRating())
                        .userRatingsTotal(details.getUserRatingsTotal())
                        .address(details.getAddress())
                        .googlePlaceId(
                                existing.getGooglePlaceId() != null
                                        ? existing.getGooglePlaceId()
                                        : details.getGooglePlaceId())
                        .origin(existing.getOrigin())
                        .permanentlyClosed(
                                details.closedStatus() != null
                                        ? details.closedStatus()
                                        : existing.getPermanentlyClosed())
                        .build();
        return placePersistService.upsertPreservingOrigin(incoming);
    }

    public Place geocodeIfMissing(Place place) {
        if (place.getLatitude() != 0d || place.getLongitude() != 0d) {
            return place;
        }
        PlaceDetails details = googlePlacesPort.getPlaceFromText(place.getName(), place.getCity());
        if (details == null || details.getLatitude() == null || details.getLongitude() == null) {
            return place;
        }
        return placePersistService.upsertPreservingOrigin(
                place.toBuilder()
                        .latitude(details.getLatitude())
                        .longitude(details.getLongitude())
                        .origin(place.getOrigin())
                        .build());
    }

    public Optional<Place> findByGooglePlaceId(String googlePlaceId) {
        return placeRepository.findPlaceByGooglePlaceId(googlePlaceId);
    }

    public PlaceOrigin preservedOrigin(Place existing) {
        return existing.getOrigin();
    }
}
