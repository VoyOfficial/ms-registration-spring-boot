package br.voy.infrastructure.job;

import br.voy.domain.service.TouristHotspotDerivationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class TouristHotspotDerivationJob {

    private final Logger logger = LoggerFactory.getLogger(this.getClass());
    private final TouristHotspotDerivationService touristHotspotDerivationService;
    private JobScheduleRecorder jobScheduleRecorder;

    public TouristHotspotDerivationJob(
            TouristHotspotDerivationService touristHotspotDerivationService) {
        this.touristHotspotDerivationService = touristHotspotDerivationService;
    }

    @org.springframework.beans.factory.annotation.Autowired
    public void setJobScheduleRecorder(JobScheduleRecorder jobScheduleRecorder) {
        this.jobScheduleRecorder = jobScheduleRecorder;
    }

    public int run() {
        return touristHotspotDerivationService.deriveAll();
    }

    @Scheduled(cron = "${voy.jobs.tourist-hotspot.cron:0 45 4 * * *}")
    public void scheduled() {
        if (jobScheduleRecorder != null) {
            jobScheduleRecorder.record(br.voy.domain.entity.JobName.TOURIST_HOTSPOT);
            return;
        }
        logger.info("TOURIST HOTSPOT DERIVATION JOB - created {}", run());
    }
}
