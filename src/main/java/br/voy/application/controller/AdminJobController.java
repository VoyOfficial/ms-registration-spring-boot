package br.voy.application.controller;

import br.voy.application.controller.response.JobRunResponse;
import br.voy.domain.exception.StandardError;
import br.voy.domain.usecase.JobTriggerUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Admin jobs", description = "Manual batch job trigger and last-run status")
@RestController
@RequestMapping("/v1/admin/jobs")
public class AdminJobController {

    @Autowired private JobTriggerUseCase jobTriggerUseCase;

    @Operation(
            summary = "Start a batch job",
            security = {
                @SecurityRequirement(name = "bearerApiAccessToken"),
                @SecurityRequirement(name = "userJwt")
            })
    @ApiResponse(
            responseCode = "202",
            description = "Job accepted",
            content = @Content(schema = @Schema(implementation = JobRunResponse.class)))
    @ApiResponse(
            responseCode = "401",
            description = "error.auth.unauthenticated",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ApiResponse(
            responseCode = "403",
            description = "error.auth.forbidden",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ApiResponse(
            responseCode = "404",
            description = "job.unknown",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ApiResponse(
            responseCode = "409",
            description = "job.already.running",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @PostMapping("/{jobName}/run")
    public ResponseEntity<JobRunResponse> run(
            @Parameter(description = "Job path name", required = true) @PathVariable
                    String jobName) {
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(JobRunResponse.fromDomain(jobTriggerUseCase.trigger(jobName)));
    }

    @Operation(
            summary = "List the latest run of each job",
            security = {
                @SecurityRequirement(name = "bearerApiAccessToken"),
                @SecurityRequirement(name = "userJwt")
            })
    @ApiResponse(
            responseCode = "200",
            description = "Latest runs",
            content = @Content(schema = @Schema(implementation = JobRunResponse.class)))
    @ApiResponse(
            responseCode = "401",
            description = "error.auth.unauthenticated",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ApiResponse(
            responseCode = "403",
            description = "error.auth.forbidden",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @GetMapping
    public List<JobRunResponse> latest() {
        List<JobRunResponse> body = new ArrayList<>();
        jobTriggerUseCase.latest().forEach(run -> body.add(JobRunResponse.fromDomain(run)));
        return body;
    }

    @Operation(
            summary = "Read one job run",
            security = {
                @SecurityRequirement(name = "bearerApiAccessToken"),
                @SecurityRequirement(name = "userJwt")
            })
    @ApiResponse(
            responseCode = "200",
            description = "Job run",
            content = @Content(schema = @Schema(implementation = JobRunResponse.class)))
    @ApiResponse(
            responseCode = "401",
            description = "error.auth.unauthenticated",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ApiResponse(
            responseCode = "403",
            description = "error.auth.forbidden",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ApiResponse(
            responseCode = "404",
            description = "job.run.missing",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @GetMapping("/runs/{runId}")
    public JobRunResponse find(
            @Parameter(description = "Job run id", required = true) @PathVariable Long runId) {
        return JobRunResponse.fromDomain(jobTriggerUseCase.find(runId));
    }
}
