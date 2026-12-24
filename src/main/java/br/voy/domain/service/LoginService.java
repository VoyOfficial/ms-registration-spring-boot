package br.voy.domain.service;

import br.voy.domain.entity.User;
import br.voy.domain.exception.InvalidCredentialsException;
import br.voy.domain.exception.TooManyLoginAttemptsException;
import br.voy.domain.ports.AccessTokenIssuer;
import br.voy.domain.ports.LoginAttemptPort;
import br.voy.domain.ports.PasswordHasher;
import br.voy.domain.repository.UserRepository;
import br.voy.domain.usecase.LoginUseCase;
import br.voy.domain.utils.EmailNormalizer;
import java.util.Optional;
import java.util.OptionalLong;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class LoginService implements LoginUseCase {

    @Autowired private UserRepository userRepository;

    @Autowired private PasswordHasher passwordHasher;

    @Autowired private AccessTokenIssuer accessTokenIssuer;

    @Autowired private LoginAttemptPort loginAttemptPort;

    static final String DUMMY_PASSWORD_HASH =
            "$2a$12$b1384iKRTGZkWYM304y2ruaWZk0.Zhg93cZNGUP.F1nnSPQh9oZxq";

    @Override
    public String login(String email, String password, String clientIp) {
        String normalized = EmailNormalizer.normalize(email);
        OptionalLong retryAfter = loginAttemptPort.loginRetryAfterSeconds(normalized, clientIp);
        if (retryAfter.isPresent()) {
            throw new TooManyLoginAttemptsException(retryAfter.getAsLong());
        }
        Optional<User> found = userRepository.findByEmail(normalized);
        if (found.isEmpty()
                || found.get().getPasswordHash() == null
                || found.get().getPasswordHash().isBlank()) {
            passwordHasher.matches(password == null ? "" : password, DUMMY_PASSWORD_HASH);
            loginAttemptPort.recordLoginFailure(normalized, clientIp);
            throw new InvalidCredentialsException();
        }
        if (!passwordHasher.matches(password, found.get().getPasswordHash())) {
            loginAttemptPort.recordLoginFailure(normalized, clientIp);
            throw new InvalidCredentialsException();
        }
        loginAttemptPort.resetEmail(normalized);
        OptionalLong lockedAfterSuccess =
                loginAttemptPort.loginRetryAfterSeconds(normalized, clientIp);
        if (lockedAfterSuccess.isPresent()) {
            throw new TooManyLoginAttemptsException(lockedAfterSuccess.getAsLong());
        }
        return accessTokenIssuer.issue(found.get().getId());
    }
}
