package br.voy.infrastructure.job;

import br.voy.domain.entity.PlaceSource;
import br.voy.domain.service.OpenDataIngestionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class OpenDataSyncJob {

    private final Logger logger = LoggerFactory.getLogger(this.getClass());
    private final OpenDataIngestionService openDataIngestionService;
    private JobScheduleRecorder jobScheduleRecorder;

    public OpenDataSyncJob(OpenDataIngestionService openDataIngestionService) {
        this.openDataIngestionService = openDataIngestionService;
    }

    @org.springframework.beans.factory.annotation.Autowired
    public void setJobScheduleRecorder(JobScheduleRecorder jobScheduleRecorder) {
        this.jobScheduleRecorder = jobScheduleRecorder;
    }

    public int run(String destinationSlug) {
        int created = openDataIngestionService.syncSource(destinationSlug, PlaceSource.OSM);
        return created + openDataIngestionService.syncSource(destinationSlug, PlaceSource.FSQ_OS);
    }

    public int runAll() {
        return openDataIngestionService.syncAll();
    }

    @Scheduled(cron = "${voy.jobs.open-data-sync.cron:0 0 3 * * *}")
    public void scheduled() {
        if (jobScheduleRecorder != null) {
            jobScheduleRecorder.record(br.voy.domain.entity.JobName.OPEN_DATA_SYNC);
            return;
        }
        int created = runAll();
        logger.info("OPEN DATA SYNC JOB - created {}", created);
    }
}
