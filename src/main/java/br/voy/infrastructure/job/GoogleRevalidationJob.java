package br.voy.infrastructure.job;

import br.voy.domain.entity.Place;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.service.GoogleRevalidationService;
import java.time.LocalDateTime;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class GoogleRevalidationJob {

    private final Logger logger = LoggerFactory.getLogger(this.getClass());
    private final GoogleRevalidationService googleRevalidationService;
    private final PlaceRepository placeRepository;

    public GoogleRevalidationJob(
            GoogleRevalidationService googleRevalidationService, PlaceRepository placeRepository) {
        this.googleRevalidationService = googleRevalidationService;
        this.placeRepository = placeRepository;
    }

    public int run() {
        List<Place> expired = placeRepository.findExpiredGooglePlaces(LocalDateTime.now());
        int refreshed = 0;
        for (Place place : expired) {
            Place updated = googleRevalidationService.revalidate(place);
            if (updated.getGoogleExpiresAt() != null
                    && updated.getGoogleExpiresAt().isAfter(LocalDateTime.now())) {
                refreshed++;
            }
        }
        for (Place place : placeRepository.findPlacesWithMissingCoordinates()) {
            googleRevalidationService.geocodeIfMissing(place);
        }
        return refreshed;
    }

    @Scheduled(cron = "${voy.jobs.google-revalidation.cron:0 0 2 1 * *}")
    public void scheduled() {
        logger.info("GOOGLE REVALIDATION JOB - refreshed {}", run());
    }
}
