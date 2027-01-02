package br.voy.domain.service;

import br.voy.domain.entity.JobName;
import br.voy.domain.entity.JobRun;
import br.voy.domain.entity.JobTrigger;
import br.voy.domain.entity.RoleName;
import br.voy.domain.exception.ForbiddenException;
import br.voy.domain.exception.JobAlreadyRunningException;
import br.voy.domain.exception.JobRunMissingException;
import br.voy.domain.exception.JobUnknownException;
import br.voy.domain.exception.UnauthenticatedException;
import br.voy.domain.ports.CurrentUserPort;
import br.voy.domain.repository.JobRunRepository;
import br.voy.domain.repository.RoleRepository;
import br.voy.domain.usecase.JobTriggerUseCase;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class JobTriggerService implements JobTriggerUseCase {

    private final CurrentUserPort currentUserPort;
    private final RoleRepository roleRepository;
    private final JobPipelineService jobPipelineService;
    private final JobRunRepository jobRunRepository;
    private final ExecutorService executor =
            Executors.newSingleThreadExecutor(
                    runnable -> {
                        Thread thread = new Thread(runnable, "job-admin");
                        thread.setDaemon(true);
                        return thread;
                    });

    @Autowired
    public JobTriggerService(
            CurrentUserPort currentUserPort,
            RoleRepository roleRepository,
            JobPipelineService jobPipelineService,
            JobRunRepository jobRunRepository) {
        this.currentUserPort = currentUserPort;
        this.roleRepository = roleRepository;
        this.jobPipelineService = jobPipelineService;
        this.jobRunRepository = jobRunRepository;
    }

    @Override
    public JobRun trigger(String jobName) {
        requireAdmin();
        JobName name = JobName.fromPath(jobName);
        if (name == null) {
            throw new JobUnknownException();
        }
        String owner = UUID.randomUUID().toString();
        if (!jobPipelineService.tryLock(owner)) {
            throw new JobAlreadyRunningException();
        }
        JobRun accepted;
        try {
            accepted =
                    jobRunRepository.save(
                            JobRun.builder()
                                    .jobName(name)
                                    .trigger(JobTrigger.ADMIN)
                                    .status(br.voy.domain.entity.JobRunStatus.RUNNING)
                                    .startedAt(java.time.LocalDateTime.now())
                                    .createdCount(0)
                                    .build());
        } catch (RuntimeException ex) {
            jobPipelineService.unlock(owner);
            throw ex;
        }
        executor.submit(
                () -> {
                    try {
                        jobPipelineService.finish(accepted, name, true, owner);
                    } finally {
                        jobPipelineService.unlock(owner);
                    }
                });
        return accepted;
    }

    @Override
    public List<JobRun> latest() {
        requireAdmin();
        return jobRunRepository.findLatestPerJob();
    }

    @Override
    public JobRun find(Long runId) {
        requireAdmin();
        return jobRunRepository.findById(runId).orElseThrow(JobRunMissingException::new);
    }

    private void requireAdmin() {
        Long callerId = currentUserPort.getCurrentUserId();
        if (callerId == null) {
            throw new UnauthenticatedException();
        }
        if (!roleRepository.hasRole(callerId, RoleName.ADMIN)) {
            throw new ForbiddenException();
        }
    }

    @PreDestroy
    public void shutdown() {
        executor.shutdownNow();
    }
}
