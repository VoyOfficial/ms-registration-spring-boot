package br.voy.domain.service;

import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceDetails;
import br.voy.domain.entity.PlacePhoto;
import br.voy.domain.entity.PlaceSource;
import br.voy.domain.entity.PlaceSourceLink;
import br.voy.domain.exception.PlaceMissingException;
import br.voy.domain.exception.googlePlaces.PlaceDetailsInvalidRequestApiClientException;
import br.voy.domain.exception.googlePlaces.PlaceDetailsNotFoundApiClientException;
import br.voy.domain.exception.googlePlaces.PlaceDetailsZeroResultsApiClientException;
import br.voy.domain.ports.GooglePlacesPort;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.repository.PlaceSourceLinkRepository;
import br.voy.domain.usecase.GetPlaceDetailsUseCase;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class GetPlaceDetailsService implements GetPlaceDetailsUseCase {

    private final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Autowired GooglePlacesPort googlePlacesPort;

    @Autowired PlaceRepository placeRepository;

    @Autowired PlaceSourceLinkRepository placeSourceLinkRepository;

    @Autowired OwnBasePlaceMatcher ownBasePlaceMatcher;

    @Override
    public PlaceDetails getPlaceDetails(String placeId) {

        logger.info("GET PLACES DETAILS SERVICE - GET PLACE DETAILS START - Place Id: {}", placeId);

        String key = placeId == null ? "" : placeId.trim();
        if (key.isEmpty()) {
            throw new PlaceMissingException();
        }

        boolean numeric = isNumeric(key);
        Optional<Place> local = numeric ? findByInternalId(key) : findByExternalId(key);
        if (local.isPresent()) {
            Place published =
                    ownBasePlaceMatcher
                            .canonicalPublished(local.get())
                            .orElseThrow(PlaceMissingException::new);
            PlaceDetails details = PlaceDetails.fromLocal(published, photosOf(published.getId()));
            logger.info(
                    "GET PLACES DETAILS SERVICE - GET PLACE DETAILS FINISH - Place Details: {}",
                    details.getName());
            return details;
        }
        if (numeric) {
            throw new PlaceMissingException();
        }

        PlaceDetails place = googleDetails(key);

        logger.info(
                "GET PLACES DETAILS SERVICE - GET PLACE DETAILS FINISH - Place Details: {}",
                place.getName());

        return place;
    }

    private Optional<Place> findByInternalId(String key) {
        try {
            return placeRepository.findPlaceById(Long.parseLong(key));
        } catch (NumberFormatException exception) {
            return Optional.empty();
        }
    }

    private Optional<Place> findByExternalId(String key) {
        Optional<Place> byGoogleId = placeRepository.findPlaceByGooglePlaceId(key);
        if (byGoogleId.isPresent()) {
            return byGoogleId;
        }
        Optional<PlaceSourceLink> link =
                placeSourceLinkRepository.findBySourceAndExternalId(PlaceSource.GOOGLE, key);
        if (link.isEmpty() || link.get().getPlaceId() == null) {
            return Optional.empty();
        }
        return placeRepository.findPlaceById(link.get().getPlaceId());
    }

    private List<PlacePhoto> photosOf(Long placeId) {
        if (placeId == null) {
            return List.of();
        }
        return placeRepository.findAllPlacePhotoById(placeId).orElse(List.of());
    }

    private PlaceDetails googleDetails(String placeId) {
        try {
            return googlePlacesPort.getPlaceDetails(placeId);
        } catch (PlaceDetailsNotFoundApiClientException
                | PlaceDetailsZeroResultsApiClientException
                | PlaceDetailsInvalidRequestApiClientException exception) {
            throw new PlaceMissingException();
        }
    }

    private static boolean isNumeric(String key) {
        for (int i = 0; i < key.length(); i++) {
            char digit = key.charAt(i);
            if (digit < '0' || digit > '9') {
                return false;
            }
        }
        return true;
    }
}
