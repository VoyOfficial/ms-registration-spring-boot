package br.voy.infrastructure.job;

import br.voy.domain.entity.JobName;
import br.voy.domain.ports.JobRunnerPort;
import br.voy.domain.service.OpenDataIngestionService;
import org.springframework.stereotype.Component;

@Component
public class JobRunnerAdapter implements JobRunnerPort {

    private final OpenDataSyncJob openDataSyncJob;
    private final CadasturSyncJob cadasturSyncJob;
    private final EntityResolutionJob entityResolutionJob;
    private final DestinationBackfillJob destinationBackfillJob;
    private final TouristHotspotDerivationJob touristHotspotDerivationJob;
    private final LocalScoreRecomputeJob localScoreRecomputeJob;
    private final CoverageReportJob coverageReportJob;
    private final GoogleRevalidationJob googleRevalidationJob;
    private final OpenDataIngestionService openDataIngestionService;

    public JobRunnerAdapter(
            OpenDataSyncJob openDataSyncJob,
            CadasturSyncJob cadasturSyncJob,
            EntityResolutionJob entityResolutionJob,
            DestinationBackfillJob destinationBackfillJob,
            TouristHotspotDerivationJob touristHotspotDerivationJob,
            LocalScoreRecomputeJob localScoreRecomputeJob,
            CoverageReportJob coverageReportJob,
            GoogleRevalidationJob googleRevalidationJob,
            OpenDataIngestionService openDataIngestionService) {
        this.openDataSyncJob = openDataSyncJob;
        this.cadasturSyncJob = cadasturSyncJob;
        this.entityResolutionJob = entityResolutionJob;
        this.destinationBackfillJob = destinationBackfillJob;
        this.touristHotspotDerivationJob = touristHotspotDerivationJob;
        this.localScoreRecomputeJob = localScoreRecomputeJob;
        this.coverageReportJob = coverageReportJob;
        this.googleRevalidationJob = googleRevalidationJob;
        this.openDataIngestionService = openDataIngestionService;
    }

    @Override
    public String lastError() {
        return openDataIngestionService.lastError();
    }

    @Override
    public int run(JobName jobName) {
        if (jobName == JobName.OPEN_DATA_SYNC) {
            return openDataSyncJob.runAll();
        }
        if (jobName == JobName.CADASTUR_SYNC) {
            return cadasturSyncJob.runAll();
        }
        if (jobName == JobName.ENTITY_RESOLUTION) {
            return entityResolutionJob.run();
        }
        if (jobName == JobName.DESTINATION_BACKFILL) {
            return destinationBackfillJob.run();
        }
        if (jobName == JobName.TOURIST_HOTSPOT) {
            return touristHotspotDerivationJob.run();
        }
        if (jobName == JobName.LOCAL_SCORE) {
            return localScoreRecomputeJob.run();
        }
        if (jobName == JobName.COVERAGE_REPORT) {
            return coverageReportJob.runAll();
        }
        if (jobName == JobName.GOOGLE_REVALIDATION) {
            return googleRevalidationJob.run();
        }
        return 0;
    }
}
