package br.voy.infrastructure.job;

import br.voy.domain.entity.Place;
import br.voy.domain.service.GoogleRevalidationService;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("job")
public class GoogleRevalidationJob {

    private final GoogleRevalidationService googleRevalidationService;

    public GoogleRevalidationJob(GoogleRevalidationService googleRevalidationService) {
        this.googleRevalidationService = googleRevalidationService;
    }

    public Place run(Place place) {
        return googleRevalidationService.revalidate(place);
    }
}
