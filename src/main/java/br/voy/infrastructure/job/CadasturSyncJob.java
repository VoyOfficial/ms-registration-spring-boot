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
public class CadasturSyncJob {

    private final Logger logger = LoggerFactory.getLogger(this.getClass());
    private final OpenDataIngestionService openDataIngestionService;
    private final DestinationRepository destinationRepository;

    public CadasturSyncJob(
            OpenDataIngestionService openDataIngestionService,
            DestinationRepository destinationRepository) {
        this.openDataIngestionService = openDataIngestionService;
        this.destinationRepository = destinationRepository;
    }

    public int run(String destinationSlug) {
        return openDataIngestionService.syncSource(destinationSlug, PlaceSource.CADASTUR);
    }

    @Scheduled(cron = "${voy.jobs.cadastur-sync.cron:0 30 3 * * *}")
    public void scheduled() {
        int created = 0;
        for (Destination destination : destinationRepository.findAll()) {
            created += run(destination.getSlug());
        }
        logger.info("CADASTUR SYNC JOB - created {}", created);
    }
}
