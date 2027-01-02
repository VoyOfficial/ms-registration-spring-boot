package br.voy.infrastructure.job;

import br.voy.domain.entity.PlaceSource;
import br.voy.domain.service.OpenDataIngestionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class CadasturSyncJob {

    private final Logger logger = LoggerFactory.getLogger(this.getClass());
    private final OpenDataIngestionService openDataIngestionService;
    private JobScheduleRecorder jobScheduleRecorder;

    public CadasturSyncJob(OpenDataIngestionService openDataIngestionService) {
        this.openDataIngestionService = openDataIngestionService;
    }

    @org.springframework.beans.factory.annotation.Autowired
    public void setJobScheduleRecorder(JobScheduleRecorder jobScheduleRecorder) {
        this.jobScheduleRecorder = jobScheduleRecorder;
    }

    public int run(String destinationSlug) {
        return openDataIngestionService.syncSource(destinationSlug, PlaceSource.CADASTUR);
    }

    public int runAll() {
        return openDataIngestionService.syncAll(PlaceSource.CADASTUR);
    }

    @Scheduled(cron = "${voy.jobs.cadastur-sync.cron:0 30 3 * * *}")
    public void scheduled() {
        if (jobScheduleRecorder != null) {
            jobScheduleRecorder.record(br.voy.domain.entity.JobName.CADASTUR_SYNC);
            return;
        }
        int created = runAll();
        logger.info("CADASTUR SYNC JOB - created {}", created);
    }
}
