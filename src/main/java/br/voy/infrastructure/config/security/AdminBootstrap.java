package br.voy.infrastructure.config.security;

import br.voy.domain.entity.RoleName;
import br.voy.domain.entity.User;
import br.voy.domain.ports.PasswordHasher;
import br.voy.domain.repository.RoleRepository;
import br.voy.domain.repository.UserRepository;
import br.voy.domain.utils.EmailNormalizer;
import br.voy.domain.utils.PasswordPolicy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class AdminBootstrap implements ApplicationRunner {

    private final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Autowired private UserRepository userRepository;

    @Autowired private RoleRepository roleRepository;

    @Autowired private PasswordHasher passwordHasher;

    @Value("${voy.security.admin.email:}")
    private String email;

    @Value("${voy.security.admin.initial-password:}")
    private String initialPassword;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (email == null
                || email.isBlank()
                || initialPassword == null
                || initialPassword.isBlank()) {
            return;
        }
        if (!PasswordPolicy.isSatisfied(initialPassword)) {
            logger.warn(
                    "ADMIN BOOTSTRAP - SKIPPED - ADMIN_INITIAL_PASSWORD does not meet the password policy");
            return;
        }
        String normalized = EmailNormalizer.normalize(email);
        if (userRepository.findByEmail(normalized).isPresent()) {
            return;
        }
        if (roleRepository.countUsers(RoleName.ADMIN) > 0) {
            return;
        }
        User saved =
                userRepository.saveUser(
                        User.builder()
                                .name("Admin")
                                .email(normalized)
                                .passwordHash(passwordHasher.hash(initialPassword))
                                .build());
        roleRepository.assign(saved.getId(), RoleName.ADMIN);
    }
}
