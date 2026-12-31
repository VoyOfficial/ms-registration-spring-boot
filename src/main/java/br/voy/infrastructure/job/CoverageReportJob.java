package br.voy.infrastructure.job;

import br.voy.domain.entity.Destination;
import br.voy.domain.repository.DestinationRepository;
import br.voy.domain.service.CoverageReportService;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class CoverageReportJob {

    private final Logger logger = LoggerFactory.getLogger(this.getClass());
    private final CoverageReportService coverageReportService;
    private final DestinationRepository destinationRepository;

    public CoverageReportJob(CoverageReportService coverageReportService) {
        this(coverageReportService, null);
    }

    @Autowired
    public CoverageReportJob(
            CoverageReportService coverageReportService,
            DestinationRepository destinationRepository) {
        this.coverageReportService = coverageReportService;
        this.destinationRepository = destinationRepository;
    }

    public Destination run(String slug, Map<String, Double> ratesBySource) {
        return coverageReportService.verifyAndStore(slug, ratesBySource);
    }

    private JobScheduleRecorder jobScheduleRecorder;

    @org.springframework.beans.factory.annotation.Autowired
    public void setJobScheduleRecorder(JobScheduleRecorder jobScheduleRecorder) {
        this.jobScheduleRecorder = jobScheduleRecorder;
    }

    public int runAll() {
        if (destinationRepository == null) {
            return 0;
        }
        int stamped = 0;
        for (Destination destination : destinationRepository.findAll()) {
            Destination stored = coverageReportService.measureAndStore(destination.getSlug());
            if (stored.coverageVerified()) {
                stamped++;
            }
        }
        return stamped;
    }

    @Scheduled(cron = "${voy.jobs.coverage-report.cron:0 30 5 * * *}")
    public void scheduled() {
        if (jobScheduleRecorder != null) {
            jobScheduleRecorder.record(br.voy.domain.entity.JobName.COVERAGE_REPORT);
            return;
        }
        int stamped = runAll();
        logger.info("COVERAGE REPORT JOB - verified {}", stamped);
    }
}
