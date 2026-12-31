package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.voy.domain.entity.RoleName;
import br.voy.domain.entity.User;
import br.voy.domain.ports.LoginAttemptPort;
import br.voy.domain.ports.PasswordHasher;
import br.voy.domain.repository.RoleRepository;
import br.voy.domain.repository.UserRepository;
import br.voy.domain.usecase.ResetAdminCredentialsResult;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ResetAdminCredentialsServiceTest {

    @Mock UserRepository userRepository;

    @Mock RoleRepository roleRepository;

    @Mock PasswordHasher passwordHasher;

    @Mock LoginAttemptPort loginAttemptPort;

    @InjectMocks ResetAdminCredentialsService service;

    @Test
    @DisplayName("Weak password does not update the admin")
    void weakPasswordDoesNotUpdate() {
        when(roleRepository.findSingleUserId(RoleName.ADMIN)).thenReturn(Optional.of(3L));

        assertEquals(
                ResetAdminCredentialsResult.WEAK_PASSWORD,
                service.reset("admin-reset@voy.test", "weak-admin"));
        verify(userRepository, never()).updateEmail(anyLong(), any());
        verify(userRepository, never()).updatePasswordHash(anyLong(), any());
        verify(loginAttemptPort, never()).clearEmailLock(any());
        verify(loginAttemptPort, never()).resetEmail(any());
    }

    @Test
    @DisplayName("Email owned by another user does not update the admin")
    void emailConflictDoesNotUpdate() {
        User admin =
                User.builder()
                        .id(3L)
                        .email("old-admin@voy.test")
                        .passwordHash("stored-hash")
                        .build();
        User other =
                User.builder().id(9L).email("taken@voy.test").passwordHash("other-hash").build();
        when(roleRepository.findSingleUserId(RoleName.ADMIN)).thenReturn(Optional.of(3L));
        when(userRepository.findById(3L)).thenReturn(Optional.of(admin));
        when(userRepository.findByEmail("taken@voy.test")).thenReturn(Optional.of(other));

        assertEquals(
                ResetAdminCredentialsResult.EMAIL_CONFLICT,
                service.reset("taken@voy.test", "Admin1!pass"));
        verify(userRepository, never()).updateEmail(anyLong(), any());
        verify(userRepository, never()).updatePasswordHash(anyLong(), any());
        verify(loginAttemptPort, never()).clearEmailLock(any());
    }

    @Test
    @DisplayName("Successful reset clears old and new email locks")
    void successClearsOldAndNewEmailLocks() {
        User admin =
                User.builder()
                        .id(3L)
                        .email("old-admin@voy.test")
                        .passwordHash("stored-hash")
                        .build();
        when(roleRepository.findSingleUserId(RoleName.ADMIN)).thenReturn(Optional.of(3L));
        when(userRepository.findById(3L)).thenReturn(Optional.of(admin));
        when(userRepository.findByEmail("new-admin@voy.test")).thenReturn(Optional.empty());
        when(passwordHasher.matches("Admin1!pass", "stored-hash")).thenReturn(false);
        when(passwordHasher.hash("Admin1!pass")).thenReturn("new-hash");

        assertEquals(
                ResetAdminCredentialsResult.RESET,
                service.reset("New-Admin@Voy.test", "Admin1!pass"));
        verify(userRepository).updateEmail(3L, "new-admin@voy.test");
        verify(userRepository).updatePasswordHash(3L, "new-hash");
        verify(loginAttemptPort).clearEmailLock("old-admin@voy.test");
        verify(loginAttemptPort).clearEmailLock("new-admin@voy.test");
        verify(loginAttemptPort, never()).resetEmail(any());
    }

    @Test
    @DisplayName("Matching email and password leave credentials and locks unchanged")
    void matchingCredentialsStayUnchanged() {
        User admin =
                User.builder()
                        .id(3L)
                        .email("admin-reset@voy.test")
                        .passwordHash("stored-hash")
                        .build();
        when(roleRepository.findSingleUserId(RoleName.ADMIN)).thenReturn(Optional.of(3L));
        when(userRepository.findById(3L)).thenReturn(Optional.of(admin));
        when(userRepository.findByEmail("admin-reset@voy.test")).thenReturn(Optional.of(admin));
        when(passwordHasher.matches("Admin1!pass", "stored-hash")).thenReturn(true);

        assertEquals(
                ResetAdminCredentialsResult.UNCHANGED,
                service.reset("admin-reset@voy.test", "Admin1!pass"));
        verify(userRepository, never()).updateEmail(anyLong(), any());
        verify(userRepository, never()).updatePasswordHash(anyLong(), any());
        verify(loginAttemptPort, never()).clearEmailLock(any());
    }
}
