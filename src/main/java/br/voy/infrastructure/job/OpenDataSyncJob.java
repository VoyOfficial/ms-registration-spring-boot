package br.voy.infrastructure.job;

import br.voy.domain.entity.Destination;
import br.voy.domain.entity.PlaceSource;
import br.voy.domain.repository.DestinationRepository;
import br.voy.domain.service.OpenDataIngestionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class OpenDataSyncJob {

    private final Logger logger = LoggerFactory.getLogger(this.getClass());
    private final OpenDataIngestionService openDataIngestionService;
    private final DestinationRepository destinationRepository;

    public OpenDataSyncJob(
            OpenDataIngestionService openDataIngestionService,
            DestinationRepository destinationRepository) {
        this.openDataIngestionService = openDataIngestionService;
        this.destinationRepository = destinationRepository;
    }

    public int run(String destinationSlug) {
        int created = openDataIngestionService.syncSource(destinationSlug, PlaceSource.OSM);
        return created + openDataIngestionService.syncSource(destinationSlug, PlaceSource.FSQ_OS);
    }

    @Scheduled(cron = "${voy.jobs.open-data-sync.cron:0 0 3 * * *}")
    public void scheduled() {
        int created = 0;
        for (Destination destination : destinationRepository.findAll()) {
            created += run(destination.getSlug());
        }
        logger.info("OPEN DATA SYNC JOB - created {}", created);
    }
}
