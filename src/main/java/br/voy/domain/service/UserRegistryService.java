package br.voy.domain.service;

import static java.util.Objects.isNull;

import br.voy.domain.entity.RoleName;
import br.voy.domain.entity.User;
import br.voy.domain.exception.EmailAlreadyExistsException;
import br.voy.domain.exception.InvalidUserException;
import br.voy.domain.exception.WeakPasswordException;
import br.voy.domain.ports.PasswordHasher;
import br.voy.domain.repository.RoleRepository;
import br.voy.domain.repository.UserRepository;
import br.voy.domain.usecase.UserRegistryUseCase;
import br.voy.domain.utils.EmailNormalizer;
import br.voy.domain.utils.PasswordPolicy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserRegistryService implements UserRegistryUseCase {

    private final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Autowired private UserRepository repository;

    @Autowired private RoleRepository roleRepository;

    @Autowired private PasswordHasher passwordHasher;

    @Override
    @Transactional
    public Long registry(User userDomain) {

        userIsValid(userDomain);
        PasswordPolicy.firstViolation(userDomain.getPassword())
                .ifPresent(
                        key -> {
                            throw new WeakPasswordException(key);
                        });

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
