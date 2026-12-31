package br.voy.domain.service;

import br.voy.domain.entity.JobName;
import br.voy.domain.entity.JobRun;
import br.voy.domain.entity.JobRunStatus;
import br.voy.domain.entity.JobTrigger;
import br.voy.domain.entity.Place;
import br.voy.domain.ports.JobLockPort;
import br.voy.domain.ports.JobRunnerPort;
import br.voy.domain.repository.JobRunRepository;
import br.voy.domain.repository.PlaceRepository;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class JobPipelineService {

    private final JobRunnerPort jobRunnerPort;
    private final JobRunRepository jobRunRepository;
    private final JobLockPort jobLockPort;
    private final DestinationProvisionService destinationProvisionService;
    private final PlaceRepository placeRepository;
    private final OpenDataIngestionService openDataIngestionService;
    private final Duration lockTtl;
    private final Duration catchUpMaxAge;
    private final int provisionLimit;

    @Autowired
    public JobPipelineService(
            JobRunnerPort jobRunnerPort,
            JobRunRepository jobRunRepository,
            JobLockPort jobLockPort,
            DestinationProvisionService destinationProvisionService,
            PlaceRepository placeRepository,
            OpenDataIngestionService openDataIngestionService,
            @Value("${voy.jobs.lock-ttl:45m}") Duration lockTtl,
            @Value("${voy.jobs.catch-up-max-age:20h}") Duration catchUpMaxAge,
            @Value("${voy.jobs.catch-up-provision-limit:20}") int provisionLimit) {
        this.jobRunnerPort = jobRunnerPort;
        this.jobRunRepository = jobRunRepository;
        this.jobLockPort = jobLockPort;
        this.destinationProvisionService = destinationProvisionService;
        this.placeRepository = placeRepository;
        this.openDataIngestionService = openDataIngestionService;
        this.lockTtl = lockTtl;
        this.catchUpMaxAge = catchUpMaxAge;
        this.provisionLimit = provisionLimit;
    }

    public void recoverStale() {
        try {
            if (jobLockPort.expired()) {
                jobRunRepository.failStaleRunning(
                        LocalDateTime.now().minus(lockTtl), "stale after sleep");
            }
        } catch (RuntimeException ignored) {
            return;
        }
    }

    public void recoverOrphans() {
        try {
            jobRunRepository.failAllRunning("stale after sleep");
            jobLockPort.releaseAll();
        } catch (RuntimeException ignored) {
            return;
        }
    }

    public boolean pipelineFresh() {
        try {
            return jobRunRepository
                    .findLatestSucceeded(JobName.PIPELINE)
                    .map(JobRun::getFinishedAt)
                    .filter(
                            finished ->
                                    finished != null
                                            && finished.isAfter(
                                                    LocalDateTime.now().minus(catchUpMaxAge)))
                    .isPresent();
        } catch (RuntimeException ex) {
            return false;
        }
    }

    public JobRun execute(
            JobName jobName, JobTrigger trigger, boolean alreadyLocked, String owner) {
        recoverStale();
        String lockOwner = owner == null ? UUID.randomUUID().toString() : owner;
        if (!alreadyLocked && !jobLockPort.tryAcquire(lockOwner, lockTtl)) {
            throw new br.voy.domain.exception.JobAlreadyRunningException();
        }
        JobRun running =
                jobRunRepository.save(
                        JobRun.builder()
                                .jobName(jobName)
                                .trigger(trigger)
                                .status(JobRunStatus.RUNNING)
                                .startedAt(LocalDateTime.now())
                                .createdCount(0)
                                .build());
        openDataIngestionService.clearLastError();
        return finish(running, jobName, alreadyLocked, lockOwner);
    }

    public JobRun finish(JobRun running, JobName jobName, boolean alreadyLocked, String lockOwner) {
        try {
            openDataIngestionService.clearLastError();
            int created = runBody(jobName);
            return jobRunRepository.save(
                    running.toBuilder()
                            .status(JobRunStatus.SUCCEEDED)
                            .finishedAt(LocalDateTime.now())
                            .createdCount(created)
                            .errorMessage(shortError(jobRunnerPort.lastError()))
                            .build());
        } catch (RuntimeException ex) {
            return jobRunRepository.save(
                    running.toBuilder()
                            .status(JobRunStatus.FAILED)
                            .finishedAt(LocalDateTime.now())
                            .errorMessage(ex.getMessage())
                            .build());
        } finally {
            if (!alreadyLocked) {
                jobLockPort.release(lockOwner);
            }
        }
    }

    public boolean tryLock(String owner) {
        recoverStale();
        return jobLockPort.tryAcquire(owner, lockTtl);
    }

    public void unlock(String owner) {
        jobLockPort.release(owner);
    }

    private int runBody(JobName jobName) {
        if (jobName != JobName.PIPELINE) {
            return jobRunnerPort.run(jobName);
        }
        int created = 0;
        List<Place> missing = placeRepository.findPlacesMissingDestination();
        destinationProvisionService.provisionMissing(missing, provisionLimit);
        created += jobRunnerPort.run(JobName.OPEN_DATA_SYNC);
        created += jobRunnerPort.run(JobName.CADASTUR_SYNC);
        created += jobRunnerPort.run(JobName.ENTITY_RESOLUTION);
        created += jobRunnerPort.run(JobName.DESTINATION_BACKFILL);
        created += jobRunnerPort.run(JobName.TOURIST_HOTSPOT);
        created += jobRunnerPort.run(JobName.LOCAL_SCORE);
        created += jobRunnerPort.run(JobName.COVERAGE_REPORT);
        return created;
    }

    private static String shortError(String message) {
        if (message == null || message.isBlank()) {
            return null;
        }
        return message.length() <= 500 ? message : message.substring(0, 500);
    }
}
