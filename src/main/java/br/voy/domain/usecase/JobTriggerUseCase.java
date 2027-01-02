package br.voy.domain.usecase;

import br.voy.domain.entity.JobRun;
import java.util.List;

public interface JobTriggerUseCase {

    JobRun trigger(String jobName);

    List<JobRun> latest();

    JobRun find(Long runId);
}
