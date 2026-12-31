package br.voy.application.controller.response;

import br.voy.domain.entity.JobRun;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Schema(name = "JobRunResponse", description = "Recorded batch job execution")
public class JobRunResponse {

    @Schema(description = "Job run id", example = "12")
    private Long runId;

    @Schema(description = "Job path name", example = "pipeline")
    private String jobName;

    @Schema(description = "How the run started", example = "ADMIN")
    private String trigger;

    @Schema(description = "Run status", example = "RUNNING")
    private String status;

    @Schema(description = "Start timestamp", example = "2026-12-31T03:00:00")
    private LocalDateTime startedAt;

    @Schema(description = "Finish timestamp", example = "2026-12-31T03:12:00")
    private LocalDateTime finishedAt;

    @Schema(description = "Rows created or updated", example = "18")
    private Integer createdCount;

    @Schema(description = "Short error when the run failed", example = "stale after sleep")
    private String errorMessage;

    public static JobRunResponse fromDomain(JobRun run) {
        return new JobRunResponse(
                run.getId(),
                run.getJobName() == null ? null : run.getJobName().path(),
                run.getTrigger() == null ? null : run.getTrigger().name(),
                run.getStatus() == null ? null : run.getStatus().name(),
                run.getStartedAt(),
                run.getFinishedAt(),
                run.getCreatedCount(),
                run.getErrorMessage());
    }
}
