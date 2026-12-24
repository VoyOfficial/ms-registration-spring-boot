package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import br.voy.UserDatas;
import br.voy.domain.entity.RoleName;
import br.voy.domain.entity.User;
import br.voy.domain.exception.EmailAlreadyExistsException;
import br.voy.domain.exception.InvalidUserException;
import br.voy.domain.exception.TooManySignupAttemptsException;
import br.voy.domain.ports.LoginAttemptPort;
import br.voy.domain.ports.PasswordHasher;
import br.voy.domain.repository.RoleRepository;
import br.voy.domain.repository.UserRepository;
import java.util.Optional;
import java.util.OptionalLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class UserRegistryServiceTest {

    @Mock UserRepository repository;

    @Mock RoleRepository roleRepository;

    @Mock PasswordHasher passwordHasher;

    @Mock LoginAttemptPort loginAttemptPort;

    @InjectMocks UserRegistryService service;

    @BeforeEach
    void allowSignup() {
        when(loginAttemptPort.signupRetryAfterSeconds(any())).thenReturn(OptionalLong.empty());
    }

    @Test
    @DisplayName("Must to Registry an User")
    void mustToRegistryAnUser() {

        var expectedUserId = UserDatas.ID;
        var userDomain = UserDatas.makeAnUserDomain(expectedUserId);
        var saved = UserDatas.makeAnUserDomain(expectedUserId);

        when(repository.findByEmail(UserDatas.EMAIL)).thenReturn(Optional.empty());
        when(passwordHasher.hash(UserDatas.PASSWORD)).thenReturn("$2a$12$hash");
        when(repository.saveUser(any(User.class))).thenReturn(saved);

        var userId = service.registry(userDomain, "127.0.0.1");

        assertEquals(expectedUserId, userId);

        verify(repository, times(1)).saveUser(any(User.class));
        verify(roleRepository).assign(expectedUserId, RoleName.USER);
        verify(passwordHasher).hash(UserDatas.PASSWORD);
        verify(loginAttemptPort).recordSignupAttempt("127.0.0.1");
    }

    @Test
    @DisplayName("Duplicate email is rejected before save")
    void duplicateEmailIsRejected() {
        var userDomain = UserDatas.makeAnUserDomain();
        when(repository.findByEmail(UserDatas.EMAIL)).thenReturn(Optional.of(userDomain));

        assertThrows(
                EmailAlreadyExistsException.class, () -> service.registry(userDomain, "127.0.0.1"));

        verify(repository, never()).saveUser(any());
        verify(loginAttemptPort).recordSignupAttempt("127.0.0.1");
    }

    @Test
    @DisplayName("Don't should to Registry an User when this is Invalid")
    void dontShouldRegistryAnUser() {

        // scenario
        var invalidUser = UserDatas.makeAnInvalidUserDomain();
        var expectedMessage = "invalid.user.default.message";

        // action

        var raisedException =
                assertThrows(
                        InvalidUserException.class,
                        () -> service.registry(invalidUser, "127.0.0.1"));

        // validation
        assertEquals(InvalidUserException.class, raisedException.getClass());
        assertEquals(expectedMessage, raisedException.getMessage());
        verify(loginAttemptPort, never()).recordSignupAttempt(any());
    }

    @Test
    @DisplayName("Don't should to Registry an User when this is Null")
    void dontShouldRegistryAnUserWhenUserIsNull() {

        // scenario
        User invalidUser = null;

        var expectedMessage = "invalid.user.default.message";

        // action

        var raisedException =
                assertThrows(
                        InvalidUserException.class,
                        () -> service.registry(invalidUser, "127.0.0.1"));

        // validation
        assertEquals(InvalidUserException.class, raisedException.getClass());
        assertEquals(expectedMessage, raisedException.getMessage());
        verify(loginAttemptPort, never()).recordSignupAttempt(any());
    }

    @Test
    @DisplayName("Blocked signup skips persistence")
    void blockedSignupSkipsPersistence() {
        when(loginAttemptPort.signupRetryAfterSeconds("127.0.0.1"))
                .thenReturn(OptionalLong.of(15L));
        var userDomain = UserDatas.makeAnUserDomain();

        TooManySignupAttemptsException thrown =
                assertThrows(
                        TooManySignupAttemptsException.class,
                        () -> service.registry(userDomain, "127.0.0.1"));

        assertEquals(15L, thrown.getRetryAfterSeconds());
        verify(repository, never()).findByEmail(any());
        verify(repository, never()).saveUser(any());
        verify(loginAttemptPort, never()).recordSignupAttempt(any());
    }
}
