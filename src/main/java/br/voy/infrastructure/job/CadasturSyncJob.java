package br.voy.infrastructure.job;

import br.voy.domain.entity.PlaceSource;
import br.voy.domain.service.OpenDataIngestionService;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("job")
public class CadasturSyncJob {

    private final OpenDataIngestionService openDataIngestionService;

    public CadasturSyncJob(OpenDataIngestionService openDataIngestionService) {
        this.openDataIngestionService = openDataIngestionService;
    }

    public int run(String destinationSlug) {
        return openDataIngestionService.syncSource(destinationSlug, PlaceSource.CADASTUR);
    }
}
