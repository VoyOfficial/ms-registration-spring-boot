package br.voy.domain.ports;

import br.voy.domain.entity.JobName;

public interface JobRunnerPort {

    int run(JobName jobName);

    default String lastError() {
        return null;
    }
}
