package br.voy.domain.repository;

import br.voy.domain.entity.JobName;
import br.voy.domain.entity.JobRun;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface JobRunRepository {

    JobRun save(JobRun run);

    Optional<JobRun> findById(Long id);

    Optional<JobRun> findLatest(JobName jobName);

    List<JobRun> findLatestPerJob();

    Optional<JobRun> findLatestSucceeded(JobName jobName);

    int failStaleRunning(LocalDateTime cutoff, String errorMessage);

    int failAllRunning(String errorMessage);
}
