package br.voy.domain.service;

import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceDetails;
import br.voy.domain.entity.SponsorshipEligibility;
import br.voy.domain.exception.CityDifferentPlaceRecommendationException;
import br.voy.domain.exception.PlaceAlreadyExistsException;
import br.voy.domain.exception.SponsorshipNotEligibleException;
import br.voy.domain.ports.GooglePlacesPort;
import br.voy.domain.ports.SponsorshipEligibilityPort;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.usecase.PlaceRegistryUseCase;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class PlaceRegistryService implements PlaceRegistryUseCase {

    private final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Autowired private PlaceRepository repository;

    @Autowired private GooglePlacesPort googlePlacesPort;

    @Autowired private SponsorshipEligibilityPort sponsorshipEligibilityPort;

    @Override
    public Long registry(Place placeDomain) {

        logger.info("PLACE REGISTRY SERVICE - REGISTRY - Place: {}", placeDomain.getName());

        verifySponsorshipEligibility(
                sponsorshipEligibilityPort.resolveForRegistration(
                        placeDomain.getName(), placeDomain.getCity()));

        var recommendedPlace = processingDataPlace(placeDomain);

        verifyIfPlaceAlreadyExistsInDatabase(recommendedPlace.getGooglePlaceId());
        LocalDate startRecommendation =
                recommendedPlace.getStartRecommendation() != null
                        ? recommendedPlace.getStartRecommendation()
                        : LocalDate.now();
        recommendedPlace.setStatus(true);
        recommendedPlace.setStartRecommendation(startRecommendation);
        recommendedPlace.setCreatedAt(LocalDate.now());
        recommendedPlace.setEndRecommendation(startRecommendation.plusMonths(1));

        Place savedPlace = repository.savePlace(recommendedPlace);

        logger.info(
                "PLACE REGISTRY SERVICE - REGISTRY - Registered Recommended Place: {}",
                savedPlace.getName());

        return savedPlace.getId();
    }

    private Place processingDataPlace(Place placeDomain) {

        logger.info("PLACE REGISTRY SERVICE - Starting processing Data of Place");

        PlaceDetails placeDetails =
                googlePlacesPort.getPlaceFromText(placeDomain.getName(), placeDomain.getCity());

        String city = extractCityOfPlaceDetails(placeDomain.getCity(), placeDetails.getAddress());

        logger.info("PLACE REGISTRY SERVICE - Ending processing Data of Place");

        return Place.builder()
                .googlePlaceId(placeDetails.getGooglePlaceId())
                .name(PlaceRowDefaults.name(placeDetails.getName()))
                .contact(PlaceRowDefaults.contact(placeDetails.getContact()))
                .address(PlaceRowDefaults.address(placeDetails.getAddress()))
                .photos(placeDetails.getPhotos())
                .city(PlaceRowDefaults.city(city))
                .ranking(placeDomain.getRanking())
                .startRecommendation(placeDomain.getStartRecommendation())
                .createdAt(LocalDate.from(ZonedDateTime.now(ZoneId.of("UTC"))))
                .latitude(placeDetails.getLatitude())
                .longitude(placeDetails.getLongitude())
                .build();
    }

    private String extractCityOfPlaceDetails(String placeDomainCity, String googlePlaceAddress) {

        // The number 1 in split(", ") is used to retrieve the second part of the split string,
        // which should contain the city and state.
        // Then, the number 0 in split(" - ") is used to extract only the city.
        String extractedCity = googlePlaceAddress.split(", ")[1].split(" - ")[0].trim();

        if (!extractedCity.contentEquals(placeDomainCity)) {
            extractedCity = googlePlaceAddress.split(", ")[2].split(" - ")[0].trim();
        }

        if (!extractedCity.contentEquals(placeDomainCity)) {
            throw new CityDifferentPlaceRecommendationException();
        }

        return extractedCity;
    }

    private void verifyIfPlaceAlreadyExistsInDatabase(String googlePlaceId) {

        logger.info("PLACE REGISTRY SERVICE - Verify If Place Already Exists In Database");

        if (repository.findPlaceByGooglePlaceId(googlePlaceId).isPresent()) {

            logger.info("PLACE REGISTRY SERVICE - Place Already Exists In Database");
            throw new PlaceAlreadyExistsException();
        }
    }

    private void verifySponsorshipEligibility(SponsorshipEligibility eligibility) {
        if (eligibility == null || !eligibility.isEligible()) {
            logger.info(
                    "PLACE REGISTRY SERVICE - Sponsorship not eligible: approved={}, subscriptionActive={}",
                    eligibility != null && eligibility.isApproved(),
                    eligibility != null && eligibility.isSubscriptionActive());
            throw new SponsorshipNotEligibleException();
        }
    }
}
