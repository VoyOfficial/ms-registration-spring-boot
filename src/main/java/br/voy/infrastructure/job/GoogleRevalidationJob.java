package br.voy.infrastructure.job;

import br.voy.domain.entity.Place;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.service.GoogleRevalidationService;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("job")
public class GoogleRevalidationJob {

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
        return refreshed;
    }
}
