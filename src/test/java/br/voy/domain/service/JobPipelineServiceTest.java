package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import br.voy.domain.entity.JobName;
import br.voy.domain.entity.JobRun;
import br.voy.domain.entity.JobRunStatus;
import br.voy.domain.entity.JobTrigger;
import br.voy.domain.ports.JobLockPort;
import br.voy.domain.ports.JobRunnerPort;
import br.voy.domain.repository.JobRunRepository;
import br.voy.domain.repository.PlaceRepository;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class JobPipelineServiceTest {

    @Mock private JobRunnerPort jobRunnerPort;
    @Mock private JobRunRepository jobRunRepository;
    @Mock private JobLockPort jobLockPort;
    @Mock private DestinationProvisionService destinationProvisionService;
    @Mock private PlaceRepository placeRepository;
    @Mock private OpenDataIngestionService openDataIngestionService;

    @Test
    @DisplayName("Pipeline runs ingest jobs in order and records success")
    void pipelineRecordsSuccess() {
        when(jobLockPort.expired()).thenReturn(true);
        when(jobLockPort.tryAcquire(anyString(), any())).thenReturn(true);
        when(jobRunRepository.save(any()))
                .thenAnswer(
                        invocation -> {
                            JobRun run = invocation.getArgument(0);
                            return run.getId() == null ? run.toBuilder().id(1L).build() : run;
                        });
        when(placeRepository.findPlacesMissingDestination()).thenReturn(List.of());
        when(destinationProvisionService.provisionMissing(
                        any(), org.mockito.ArgumentMatchers.eq(20)))
                .thenReturn(0);
        when(jobRunnerPort.run(JobName.OPEN_DATA_SYNC)).thenReturn(2);
        when(jobRunnerPort.run(JobName.CADASTUR_SYNC)).thenReturn(0);
        when(jobRunnerPort.run(JobName.ENTITY_RESOLUTION)).thenReturn(0);
        when(jobRunnerPort.run(JobName.DESTINATION_BACKFILL)).thenReturn(0);
        when(jobRunnerPort.run(JobName.TOURIST_HOTSPOT)).thenReturn(0);
        when(jobRunnerPort.run(JobName.LOCAL_SCORE)).thenReturn(0);
        when(jobRunnerPort.run(JobName.COVERAGE_REPORT)).thenReturn(1);
        when(jobRunnerPort.lastError()).thenReturn("destination timeout");
        JobPipelineService service =
                new JobPipelineService(
                        jobRunnerPort,
                        jobRunRepository,
                        jobLockPort,
                        destinationProvisionService,
                        placeRepository,
                        openDataIngestionService,
                        Duration.ofMinutes(45),
                        Duration.ofHours(20),
                        20);

        JobRun result = service.execute(JobName.PIPELINE, JobTrigger.ADMIN, false, "owner");

        assertEquals(JobRunStatus.SUCCEEDED, result.getStatus());
        assertEquals(3, result.getCreatedCount());
        assertEquals("destination timeout", result.getErrorMessage());
    }
}
