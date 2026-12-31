package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

import br.voy.domain.entity.RoleName;
import br.voy.domain.exception.ForbiddenException;
import br.voy.domain.exception.JobUnknownException;
import br.voy.domain.exception.UnauthenticatedException;
import br.voy.domain.ports.CurrentUserPort;
import br.voy.domain.repository.JobRunRepository;
import br.voy.domain.repository.RoleRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class JobTriggerServiceTest {

    @Mock private CurrentUserPort currentUserPort;
    @Mock private RoleRepository roleRepository;
    @Mock private JobPipelineService jobPipelineService;
    @Mock private JobRunRepository jobRunRepository;

    @InjectMocks private JobTriggerService service;

    @Test
    @DisplayName("Missing user is unauthenticated")
    void missingUserIsUnauthenticated() {
        when(currentUserPort.getCurrentUserId()).thenReturn(null);
        assertThrows(UnauthenticatedException.class, () -> service.trigger("pipeline"));
    }

    @Test
    @DisplayName("Non admin is forbidden")
    void nonAdminIsForbidden() {
        when(currentUserPort.getCurrentUserId()).thenReturn(3L);
        when(roleRepository.hasRole(3L, RoleName.ADMIN)).thenReturn(false);
        assertThrows(ForbiddenException.class, () -> service.trigger("pipeline"));
    }

    @Test
    @DisplayName("Unknown job name is rejected")
    void unknownJobIsRejected() {
        when(currentUserPort.getCurrentUserId()).thenReturn(1L);
        when(roleRepository.hasRole(1L, RoleName.ADMIN)).thenReturn(true);
        assertThrows(JobUnknownException.class, () -> service.trigger("not-a-job"));
    }

    @Test
    @DisplayName("Failed RUNNING insert releases the lock")
    void failedInsertReleasesLock() {
        when(currentUserPort.getCurrentUserId()).thenReturn(1L);
        when(roleRepository.hasRole(1L, br.voy.domain.entity.RoleName.ADMIN)).thenReturn(true);
        when(jobPipelineService.tryLock(org.mockito.ArgumentMatchers.anyString())).thenReturn(true);
        when(jobRunRepository.save(org.mockito.ArgumentMatchers.any()))
                .thenThrow(new IllegalStateException("db"));

        org.junit.jupiter.api.Assertions.assertThrows(
                IllegalStateException.class, () -> service.trigger("pipeline"));
        org.mockito.Mockito.verify(jobPipelineService)
                .unlock(org.mockito.ArgumentMatchers.anyString());
    }
}
