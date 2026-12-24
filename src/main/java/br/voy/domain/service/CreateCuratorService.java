package br.voy.domain.service;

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
import br.voy.domain.usecase.CreateCuratorUseCase;
import br.voy.domain.utils.EmailNormalizer;
import br.voy.domain.utils.PasswordPolicy;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CreateCuratorService implements CreateCuratorUseCase {

    @Autowired private CurrentUserPort currentUserPort;

    @Autowired private UserRepository userRepository;

    @Autowired private RoleRepository roleRepository;

    @Autowired private CuratorRepository curatorRepository;

    @Autowired private PasswordHasher passwordHasher;

    @Override
    @Transactional
    public Long create(String name, String email, String password) {
        Long callerId = currentUserPort.getCurrentUserId();
        if (callerId == null) {
            throw new UnauthenticatedException();
        }
        if (!roleRepository.hasRole(callerId, RoleName.ADMIN)) {
            throw new ForbiddenException();
        }
        PasswordPolicy.firstViolation(password)
                .ifPresent(
                        key -> {
                            throw new WeakPasswordException(key);
                        });

        String normalized = EmailNormalizer.normalize(email);
        if (userRepository.findByEmail(normalized).isPresent()) {
            throw new EmailAlreadyExistsException();
        }

        User saved =
                userRepository.saveUser(
                        User.builder()
                                .name(name)
                                .email(normalized)
                                .passwordHash(passwordHasher.hash(password))
                                .build());
        roleRepository.assign(saved.getId(), RoleName.CURATOR);
        curatorRepository.createActive(saved.getId());
        return saved.getId();
    }
}
