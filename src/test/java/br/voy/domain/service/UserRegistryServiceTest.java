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
import br.voy.domain.exception.WeakPasswordException;
import br.voy.domain.ports.PasswordHasher;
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
class UserRegistryServiceTest {

    @Mock UserRepository repository;

    @Mock RoleRepository roleRepository;

    @Mock PasswordHasher passwordHasher;

    @InjectMocks UserRegistryService service;

    @Test
    @DisplayName("Must to Registry an User")
    void mustToRegistryAnUser() {

        var expectedUserId = UserDatas.ID;
        var userDomain = UserDatas.makeAnUserDomain(expectedUserId);
        var saved = UserDatas.makeAnUserDomain(expectedUserId);

        when(repository.findByEmail(UserDatas.EMAIL)).thenReturn(Optional.empty());
        when(passwordHasher.hash(UserDatas.PASSWORD)).thenReturn("$2a$12$hash");
        when(repository.saveUser(any(User.class))).thenReturn(saved);

        var userId = service.registry(userDomain);

        assertEquals(expectedUserId, userId);

        verify(repository, times(1)).saveUser(any(User.class));
        verify(roleRepository).assign(expectedUserId, RoleName.USER);
        verify(passwordHasher).hash(UserDatas.PASSWORD);
    }

    @Test
    @DisplayName("Duplicate email is rejected before save")
    void duplicateEmailIsRejected() {
        var userDomain = UserDatas.makeAnUserDomain();
        when(repository.findByEmail(UserDatas.EMAIL)).thenReturn(Optional.of(userDomain));

        assertThrows(EmailAlreadyExistsException.class, () -> service.registry(userDomain));

        verify(repository, never()).saveUser(any());
    }

    @Test
    @DisplayName("Don't should to Registry an User when this is Invalid")
    void dontShouldRegistryAnUser() {

        // scenario
        var invalidUser = UserDatas.makeAnInvalidUserDomain();
        var expectedMessage = "invalid.user.default.message";

        // action

        var raisedException =
                assertThrows(InvalidUserException.class, () -> service.registry(invalidUser));

        // validation
        assertEquals(InvalidUserException.class, raisedException.getClass());
        assertEquals(expectedMessage, raisedException.getMessage());
    }

    @Test
    @DisplayName("Don't should to Registry an User when this is Null")
    void dontShouldRegistryAnUserWhenUserIsNull() {

        // scenario
        User invalidUser = null;

        var expectedMessage = "invalid.user.default.message";

        // action

        var raisedException =
                assertThrows(InvalidUserException.class, () -> service.registry(invalidUser));

        // validation
        assertEquals(InvalidUserException.class, raisedException.getClass());
        assertEquals(expectedMessage, raisedException.getMessage());
    }

    @Test
    @DisplayName("Weak password is rejected before save")
    void weakPasswordIsRejected() {
        var userDomain = User.builder().email(UserDatas.EMAIL).password("secret-pass").build();

        var raisedException =
                assertThrows(WeakPasswordException.class, () -> service.registry(userDomain));

        assertEquals(PasswordPolicy.UPPERCASE_KEY, raisedException.getMessage());
        verify(repository, never()).saveUser(any());
    }
}
