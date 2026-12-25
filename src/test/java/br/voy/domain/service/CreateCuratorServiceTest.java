package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.voy.domain.entity.RoleName;
import br.voy.domain.entity.User;
import br.voy.domain.exception.EmailAlreadyExistsException;
import br.voy.domain.exception.ForbiddenException;
import br.voy.domain.exception.UnauthenticatedException;
import br.voy.domain.exception.WeakPasswordException;
import br.voy.domain.ports.CurrentUserPort;
import br.voy.domain.ports.PasswordHasher;
import br.voy.domain.repository.CuratorRepository;
import br.voy.domain.repository.RoleRepository;
import br.voy.domain.repository.UserRepository;
import br.voy.domain.utils.PasswordPolicy;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CreateCuratorServiceTest {

    @Mock CurrentUserPort currentUserPort;

    @Mock UserRepository userRepository;

    @Mock RoleRepository roleRepository;

    @Mock CuratorRepository curatorRepository;

    @Mock PasswordHasher passwordHasher;

    @InjectMocks CreateCuratorService service;

    @Test
    @DisplayName("Admin creates user, CURATOR role and active curator")
    void adminCreatesCurator() {
        when(currentUserPort.getCurrentUserId()).thenReturn(1L);
        when(roleRepository.hasRole(1L, RoleName.ADMIN)).thenReturn(true);
        when(userRepository.findByEmail("ada@voy.test")).thenReturn(Optional.empty());
        when(passwordHasher.hash("Curator1!")).thenReturn("$2a$12$hash");
        when(userRepository.saveUser(any(User.class)))
                .thenReturn(User.builder().id(9L).email("ada@voy.test").build());

        Long id = service.create("Ada", "Ada@Voy.test", "Curator1!");

        assertEquals(9L, id);
        verify(roleRepository).assign(9L, RoleName.CURATOR);
        verify(curatorRepository).createActive(9L);
    }

    @Test
    @DisplayName("Missing caller is unauthenticated")
    void missingCallerIsUnauthenticated() {
        when(currentUserPort.getCurrentUserId()).thenReturn(null);

        assertThrows(
                UnauthenticatedException.class,
                () -> service.create("Ada", "ada@voy.test", "Curator1!"));
        verify(userRepository, never()).saveUser(any());
    }

    @Test
    @DisplayName("Non-admin caller is forbidden")
    void nonAdminIsForbidden() {
        when(currentUserPort.getCurrentUserId()).thenReturn(2L);
        when(roleRepository.hasRole(2L, RoleName.ADMIN)).thenReturn(false);

        assertThrows(
                ForbiddenException.class, () -> service.create("Ada", "ada@voy.test", "Curator1!"));
        verify(userRepository, never()).saveUser(any());
    }

    @Test
    @DisplayName("Duplicate email is rejected")
    void duplicateEmailIsRejected() {
        when(currentUserPort.getCurrentUserId()).thenReturn(1L);
        when(roleRepository.hasRole(1L, RoleName.ADMIN)).thenReturn(true);
        when(userRepository.findByEmail("ada@voy.test"))
                .thenReturn(Optional.of(User.builder().id(3L).email("ada@voy.test").build()));

        assertThrows(
                EmailAlreadyExistsException.class,
                () -> service.create("Ada", "ada@voy.test", "Curator1!"));
        verify(userRepository, never()).saveUser(any());
    }

    @Test
    @DisplayName("Weak curator password is rejected")
    void weakPasswordIsRejected() {
        when(currentUserPort.getCurrentUserId()).thenReturn(1L);
        when(roleRepository.hasRole(1L, RoleName.ADMIN)).thenReturn(true);

        var raisedException =
                assertThrows(
                        WeakPasswordException.class,
                        () -> service.create("Ada", "ada@voy.test", "curator-secret"));

        assertEquals(PasswordPolicy.UPPERCASE_KEY, raisedException.getMessage());
        verify(userRepository, never()).saveUser(any());
    }
}
