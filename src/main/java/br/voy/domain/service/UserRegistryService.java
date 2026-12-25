package br.voy.domain.service;

import static java.util.Objects.isNull;

import br.voy.domain.entity.RoleName;
import br.voy.domain.entity.User;
import br.voy.domain.exception.EmailAlreadyExistsException;
import br.voy.domain.exception.InvalidUserException;
import br.voy.domain.exception.TooManySignupAttemptsException;
import br.voy.domain.ports.PasswordHasher;
import br.voy.domain.ports.SignupAttemptPort;
import br.voy.domain.repository.RoleRepository;
import br.voy.domain.repository.UserRepository;
import br.voy.domain.usecase.UserRegistryUseCase;
import br.voy.domain.utils.EmailNormalizer;
import br.voy.domain.utils.PasswordPolicy;
import java.util.OptionalLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class UserRegistryService implements UserRegistryUseCase {

    private final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Autowired private UserRepository repository;

    @Autowired private RoleRepository roleRepository;

    @Autowired private PasswordHasher passwordHasher;

    @Autowired private SignupAttemptPort signupAttemptPort;

    @Autowired private PlatformTransactionManager transactionManager;

    @Override
    public Long registry(User userDomain, String clientIp) {

        OptionalLong retryAfter = signupAttemptPort.signupRetryAfterSeconds(clientIp);
        if (retryAfter.isPresent()) {
            throw new TooManySignupAttemptsException(retryAfter.getAsLong());
        }

        userIsValid(userDomain);
        PasswordPolicy.requireSatisfied(userDomain.getPassword());

        OptionalLong consumed = signupAttemptPort.consumeSignupAttempt(clientIp);
        if (consumed.isPresent()) {
            throw new TooManySignupAttemptsException(consumed.getAsLong());
        }

        return new TransactionTemplate(transactionManager)
                .execute(status -> persistNewUser(userDomain));
    }

    private Long persistNewUser(User userDomain) {
        logger.info("USER REGISTRY SERVICE - REGISTRY");

        String email = EmailNormalizer.normalize(userDomain.getEmail());
        if (repository.findByEmail(email).isPresent()) {
            throw new EmailAlreadyExistsException();
        }

        User toSave =
                User.builder()
                        .name(userDomain.getName())
                        .surname(userDomain.getSurname())
                        .phone(userDomain.getPhone())
                        .dateBirth(userDomain.getDateBirth())
                        .maritalStatus(userDomain.getMaritalStatus())
                        .sex(userDomain.getSex())
                        .city(userDomain.getCity())
                        .state(userDomain.getState())
                        .cpf(userDomain.getCpf())
                        .occupation(userDomain.getOccupation())
                        .email(email)
                        .passwordHash(passwordHasher.hash(userDomain.getPassword()))
                        .build();

        var savedUser = repository.saveUser(toSave);
        roleRepository.assign(savedUser.getId(), RoleName.USER);

        logger.info("USER REGISTRY SERVICE - REGISTRY - Registered UserId: {}", savedUser.getId());

        return savedUser.getId();
    }

    private void userIsValid(User userDomain) {
        boolean invalid =
                isNull(userDomain)
                        || isNull(userDomain.getEmail())
                        || userDomain.getEmail().isBlank()
                        || isNull(userDomain.getPassword())
                        || userDomain.getPassword().isBlank();

        if (invalid) {
            throw new InvalidUserException();
        }
    }
}
