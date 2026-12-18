package br.voy.domain.service;

import br.voy.domain.entity.User;
import br.voy.domain.exception.InvalidCredentialsException;
import br.voy.domain.ports.AccessTokenIssuer;
import br.voy.domain.ports.PasswordHasher;
import br.voy.domain.repository.UserRepository;
import br.voy.domain.usecase.LoginUseCase;
import java.util.Locale;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class LoginService implements LoginUseCase {

    @Autowired private UserRepository userRepository;

    @Autowired private PasswordHasher passwordHasher;

    @Autowired private AccessTokenIssuer accessTokenIssuer;

    @Override
    public String login(String email, String password) {
        Optional<User> found = userRepository.findByEmail(normalize(email));
        if (found.isEmpty()
                || found.get().getPasswordHash() == null
                || found.get().getPasswordHash().isBlank()
                || !passwordHasher.matches(password, found.get().getPasswordHash())) {
            throw new InvalidCredentialsException();
        }
        return accessTokenIssuer.issue(found.get().getId());
    }

    public static String normalize(String email) {
        if (email == null) {
            return "";
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
