package br.voy.domain.service;

import br.voy.domain.entity.Destination;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceDetails;
import br.voy.domain.ports.DestinationQuotaPort;
import br.voy.domain.ports.GooglePlacesPort;
import br.voy.domain.repository.DestinationRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class GoogleRevalidationService {

    private final Logger logger = LoggerFactory.getLogger(this.getClass());

    private final GooglePlacesPort googlePlacesPort;
    private final DestinationQuotaPort destinationQuotaPort;
    private final DestinationRepository destinationRepository;
    private final DestinationQuotaCalculator quotaCalculator;
    private final PlacePersistService placePersistService;
    private final DestinationAssignment destinationAssignment;
    private final int ttlDays;

    @Autowired
    public GoogleRevalidationService(
            GooglePlacesPort googlePlacesPort,
            DestinationQuotaPort destinationQuotaPort,
            DestinationRepository destinationRepository,
            DestinationQuotaCalculator quotaCalculator,
            PlacePersistService placePersistService,
            @Value("${voy.places.google.ttl-days:30}") int ttlDays,
            DestinationAssignment destinationAssignment) {
        this.googlePlacesPort = googlePlacesPort;
        this.destinationQuotaPort = destinationQuotaPort;
        this.destinationRepository = destinationRepository;
        this.quotaCalculator = quotaCalculator;
        this.placePersistService = placePersistService;
        this.ttlDays = ttlDays;
        this.destinationAssignment = destinationAssignment;
    }

    public Place revalidate(Place place) {
        if (place == null
                || place.getGooglePlaceId() == null
                || place.getGooglePlaceId().isBlank()) {
            return place;
        }
        place = rememberDestination(place);
        if (!consumeQuota(place)) {
            return place;
        }
        try {
            PlaceDetails details = googlePlacesPort.getPlaceDetails(place.getGooglePlaceId());
            if (details == null) {
                return place;
            }
            LocalDateTime now = LocalDateTime.now();
            return placePersistService.upsertPreservingOrigin(
                    place.toBuilder()
                            .rating(details.getRating())
                            .userRatingsTotal(details.getUserRatingsTotal())
                            .address(
                                    details.getAddress() != null
                                            ? details.getAddress()
                                            : place.getAddress())
                            .googleSyncedAt(now)
                            .googleExpiresAt(now.plusDays(ttlDays))
                            .origin(place.getOrigin())
                            .build());
        } catch (RuntimeException ex) {
            logger.warn(
                    "GOOGLE REVALIDATION SERVICE - keeping place {} after failure: {}",
                    place.getId(),
                    ex.getMessage());
            return place;
        }
    }

    private Place rememberDestination(Place place) {
        if (destinationAssignment == null || place.getDestinationId() != null) {
            return place;
        }
        Place assigned = destinationAssignment.assign(place);
        if (assigned.getDestinationId() == null) {
            return place;
        }
        return placePersistService.upsertPreservingOrigin(assigned);
    }

    private boolean consumeQuota(Place place) {
        if (place.getDestinationId() == null) {
            return false;
        }
        Optional<Destination> destination =
                destinationRepository.findById(place.getDestinationId());
        if (destination.isEmpty() || !destination.get().hasQuota()) {
            return false;
        }
        int limit = quotaCalculator.effectiveDailyLimit(destination.get(), LocalDate.now());
        return destinationQuotaPort.tryConsume(place.getDestinationId(), LocalDate.now(), limit);
    }
}
