package br.voy.application.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.domain.entity.JobName;
import br.voy.domain.entity.JobRun;
import br.voy.domain.entity.JobRunStatus;
import br.voy.domain.entity.JobTrigger;
import br.voy.domain.exception.ForbiddenException;
import br.voy.domain.exception.JobUnknownException;
import br.voy.domain.exception.UnauthenticatedException;
import br.voy.domain.usecase.JobTriggerUseCase;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class AdminJobControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockBean private JobTriggerUseCase jobTriggerUseCase;

    @Test
    @DisplayName("Missing user token returns 401")
    void missingUserIsUnauthorized() throws Exception {
        when(jobTriggerUseCase.trigger(any())).thenThrow(new UnauthenticatedException());
        mockMvc.perform(post("/v1/admin/jobs/pipeline/run")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("A non-admin user returns 403")
    void nonAdminIsForbidden() throws Exception {
        when(jobTriggerUseCase.trigger(any())).thenThrow(new ForbiddenException());
        mockMvc.perform(post("/v1/admin/jobs/pipeline/run")).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Unknown job returns 404")
    void unknownJobIsNotFound() throws Exception {
        when(jobTriggerUseCase.trigger(any())).thenThrow(new JobUnknownException());
        mockMvc.perform(post("/v1/admin/jobs/not-a-job/run")).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Admin trigger returns 202")
    void adminTriggerAccepted() throws Exception {
        when(jobTriggerUseCase.trigger("pipeline"))
                .thenReturn(
                        JobRun.builder()
                                .id(4L)
                                .jobName(JobName.PIPELINE)
                                .trigger(JobTrigger.ADMIN)
                                .status(JobRunStatus.RUNNING)
                                .startedAt(LocalDateTime.now())
                                .createdCount(0)
                                .build());
        mockMvc.perform(post("/v1/admin/jobs/pipeline/run")).andExpect(status().isAccepted());
    }

    @Test
    @DisplayName("Latest runs return 200")
    void latestRunsOk() throws Exception {
        when(jobTriggerUseCase.latest()).thenReturn(List.of());
        mockMvc.perform(get("/v1/admin/jobs")).andExpect(status().isOk());
    }

    @Test
    @DisplayName("Missing run returns 404")
    void missingRunIsNotFound() throws Exception {
        when(jobTriggerUseCase.find(anyLong()))
                .thenThrow(new br.voy.domain.exception.JobRunMissingException());
        mockMvc.perform(get("/v1/admin/jobs/runs/99")).andExpect(status().isNotFound());
    }
}
