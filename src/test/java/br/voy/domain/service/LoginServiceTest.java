package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.voy.domain.entity.User;
import br.voy.domain.exception.InvalidCredentialsException;
import br.voy.domain.ports.AccessTokenIssuer;
import br.voy.domain.ports.PasswordHasher;
import br.voy.domain.repository.UserRepository;
import java.util.Optional;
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

    @InjectMocks LoginService service;

    @Test
    @DisplayName("Valid credentials return the issued token")
    void validCredentialsReturnToken() {
        User user = User.builder().id(7L).email("ada@voy.test").passwordHash("hash").build();
        when(userRepository.findByEmail("ada@voy.test")).thenReturn(Optional.of(user));
        when(passwordHasher.matches("secret", "hash")).thenReturn(true);
        when(accessTokenIssuer.issue(7L)).thenReturn("token");

        assertEquals("token", service.login("Ada@Voy.test", "secret"));
        verify(accessTokenIssuer).issue(7L);
    }

    @Test
    @DisplayName("Unknown email, wrong password and missing hash share one exception")
    void invalidCredentialsShareOneException() {
        when(userRepository.findByEmail("missing@voy.test")).thenReturn(Optional.empty());
        when(passwordHasher.matches("secret", LoginService.DUMMY_PASSWORD_HASH)).thenReturn(false);
        assertThrows(
                InvalidCredentialsException.class,
                () -> service.login("missing@voy.test", "secret"));
        verify(passwordHasher).matches("secret", LoginService.DUMMY_PASSWORD_HASH);

        User wrong = User.builder().id(1L).email("ada@voy.test").passwordHash("hash").build();
        when(userRepository.findByEmail("ada@voy.test")).thenReturn(Optional.of(wrong));
        when(passwordHasher.matches("nope", "hash")).thenReturn(false);
        assertThrows(
                InvalidCredentialsException.class, () -> service.login("ada@voy.test", "nope"));

        User noHash = User.builder().id(2L).email("plain@voy.test").build();
        when(userRepository.findByEmail("plain@voy.test")).thenReturn(Optional.of(noHash));
        when(passwordHasher.matches("secret", LoginService.DUMMY_PASSWORD_HASH)).thenReturn(false);
        assertThrows(
                InvalidCredentialsException.class, () -> service.login("plain@voy.test", "secret"));
        verify(passwordHasher, times(2)).matches("secret", LoginService.DUMMY_PASSWORD_HASH);
    }
}
