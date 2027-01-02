package br.voy.domain.entity;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder(toBuilder = true)
@AllArgsConstructor
public class JobRun {

    private final Long id;
    private final JobName jobName;
    private final JobTrigger trigger;
    private final JobRunStatus status;
    private final LocalDateTime startedAt;
    private final LocalDateTime finishedAt;
    private final int createdCount;
    private final String errorMessage;
}
