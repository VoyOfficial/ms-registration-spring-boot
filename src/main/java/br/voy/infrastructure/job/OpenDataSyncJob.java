package br.voy.infrastructure.job;

import br.voy.domain.entity.PlaceSource;
import br.voy.domain.service.OpenDataIngestionService;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("job")
public class OpenDataSyncJob {

    private final OpenDataIngestionService openDataIngestionService;

    public OpenDataSyncJob(OpenDataIngestionService openDataIngestionService) {
        this.openDataIngestionService = openDataIngestionService;
    }

    public int run(String destinationSlug) {
        int created = openDataIngestionService.syncSource(destinationSlug, PlaceSource.OSM);
        return created + openDataIngestionService.syncSource(destinationSlug, PlaceSource.FSQ_OS);
    }
}
