package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.voy.domain.entity.User;
import br.voy.domain.exception.InvalidCredentialsException;
import br.voy.domain.exception.TooManyLoginAttemptsException;
import br.voy.domain.ports.AccessTokenIssuer;
import br.voy.domain.ports.LoginAttemptPort;
import br.voy.domain.ports.PasswordHasher;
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
class LoginServiceTest {

    @Mock UserRepository userRepository;

    @Mock PasswordHasher passwordHasher;

    @Mock AccessTokenIssuer accessTokenIssuer;

    @Mock LoginAttemptPort loginAttemptPort;

    @InjectMocks LoginService service;

    @BeforeEach
    void allowAttempts() {
        when(loginAttemptPort.loginRetryAfterSeconds(any(), any()))
                .thenReturn(OptionalLong.empty());
    }

    @Test
    @DisplayName("Valid credentials return the issued token")
    void validCredentialsReturnToken() {
        User user = User.builder().id(7L).email("ada@voy.test").passwordHash("hash").build();
        when(userRepository.findByEmail("ada@voy.test")).thenReturn(Optional.of(user));
        when(passwordHasher.matches("secret", "hash")).thenReturn(true);
        when(accessTokenIssuer.issue(7L)).thenReturn("token");

        assertEquals("token", service.login("Ada@Voy.test", "secret", "127.0.0.1"));
        verify(accessTokenIssuer).issue(7L);
        verify(loginAttemptPort).resetEmail("ada@voy.test");
        verify(loginAttemptPort, never()).recordLoginFailure(any(), any());
    }

    @Test
    @DisplayName("Lock written during a successful password check still returns 429")
    void lockAfterSuccessfulPasswordDoesNotIssueToken() {
        User user = User.builder().id(7L).email("ada@voy.test").passwordHash("hash").build();
        when(userRepository.findByEmail("ada@voy.test")).thenReturn(Optional.of(user));
        when(passwordHasher.matches("secret", "hash")).thenReturn(true);
        when(loginAttemptPort.loginRetryAfterSeconds("ada@voy.test", "127.0.0.1"))
                .thenReturn(OptionalLong.empty(), OptionalLong.of(90L));

        TooManyLoginAttemptsException thrown =
                assertThrows(
                        TooManyLoginAttemptsException.class,
                        () -> service.login("ada@voy.test", "secret", "127.0.0.1"));

        assertEquals(90L, thrown.getRetryAfterSeconds());
        verify(loginAttemptPort).resetEmail("ada@voy.test");
        verify(accessTokenIssuer, never()).issue(any());
    }

    @Test
    @DisplayName("Unknown email, wrong password and missing hash share one exception")
    void invalidCredentialsShareOneException() {
        when(userRepository.findByEmail("missing@voy.test")).thenReturn(Optional.empty());
        when(passwordHasher.matches("secret", LoginService.DUMMY_PASSWORD_HASH)).thenReturn(false);
        assertThrows(
                InvalidCredentialsException.class,
                () -> service.login("missing@voy.test", "secret", "127.0.0.1"));
        verify(passwordHasher).matches("secret", LoginService.DUMMY_PASSWORD_HASH);
        verify(loginAttemptPort).recordLoginFailure("missing@voy.test", "127.0.0.1");

        User wrong = User.builder().id(1L).email("ada@voy.test").passwordHash("hash").build();
        when(userRepository.findByEmail("ada@voy.test")).thenReturn(Optional.of(wrong));
        when(passwordHasher.matches("nope", "hash")).thenReturn(false);
        assertThrows(
                InvalidCredentialsException.class,
                () -> service.login("ada@voy.test", "nope", "127.0.0.1"));
        verify(loginAttemptPort).recordLoginFailure("ada@voy.test", "127.0.0.1");

        User noHash = User.builder().id(2L).email("plain@voy.test").build();
        when(userRepository.findByEmail("plain@voy.test")).thenReturn(Optional.of(noHash));
        when(passwordHasher.matches("secret", LoginService.DUMMY_PASSWORD_HASH)).thenReturn(false);
        assertThrows(
                InvalidCredentialsException.class,
                () -> service.login("plain@voy.test", "secret", "10.0.0.1"));
        verify(passwordHasher, times(2)).matches("secret", LoginService.DUMMY_PASSWORD_HASH);
        verify(loginAttemptPort).recordLoginFailure("plain@voy.test", "10.0.0.1");
    }

    @Test
    @DisplayName("Blocked login skips user lookup and bcrypt")
    void blockedLoginSkipsUserLookupAndBcrypt() {
        when(loginAttemptPort.loginRetryAfterSeconds("ada@voy.test", "127.0.0.1"))
                .thenReturn(OptionalLong.of(42L));

        TooManyLoginAttemptsException thrown =
                assertThrows(
                        TooManyLoginAttemptsException.class,
                        () -> service.login("Ada@Voy.test", "secret", "127.0.0.1"));

        assertEquals(42L, thrown.getRetryAfterSeconds());
        verify(userRepository, never()).findByEmail(any());
        verify(passwordHasher, never()).matches(any(), any());
        verify(loginAttemptPort, never()).recordLoginFailure(any(), any());
        verify(accessTokenIssuer, never()).issue(any());
    }
}
