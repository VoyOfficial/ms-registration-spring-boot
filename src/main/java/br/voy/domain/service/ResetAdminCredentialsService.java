package br.voy.domain.service;

import br.voy.domain.entity.RoleName;
import br.voy.domain.entity.User;
import br.voy.domain.ports.LoginAttemptPort;
import br.voy.domain.ports.PasswordHasher;
import br.voy.domain.repository.RoleRepository;
import br.voy.domain.repository.UserRepository;
import br.voy.domain.usecase.ResetAdminCredentialsResult;
import br.voy.domain.usecase.ResetAdminCredentialsUseCase;
import br.voy.domain.utils.EmailNormalizer;
import br.voy.domain.utils.PasswordPolicy;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ResetAdminCredentialsService implements ResetAdminCredentialsUseCase {

    @Autowired private UserRepository userRepository;

    @Autowired private RoleRepository roleRepository;

    @Autowired private PasswordHasher passwordHasher;

    @Autowired private LoginAttemptPort loginAttemptPort;

    @Override
    @Transactional
    public ResetAdminCredentialsResult reset(String email, String rawPassword) {
        Optional<Long> adminId = roleRepository.findSingleUserId(RoleName.ADMIN);
        if (adminId.isEmpty()) {
            return ResetAdminCredentialsResult.NO_ADMIN;
        }
        if (!PasswordPolicy.isSatisfied(rawPassword)) {
            return ResetAdminCredentialsResult.WEAK_PASSWORD;
        }
        Optional<User> admin = userRepository.findById(adminId.get());
        if (admin.isEmpty()) {
            return ResetAdminCredentialsResult.NO_ADMIN;
        }
        String normalized = EmailNormalizer.normalize(email);
        Optional<User> owner = userRepository.findByEmail(normalized);
        if (owner.isPresent() && !adminId.get().equals(owner.get().getId())) {
            return ResetAdminCredentialsResult.EMAIL_CONFLICT;
        }
        String currentEmail = EmailNormalizer.normalize(admin.get().getEmail());
        boolean sameEmail = normalized.equals(currentEmail);
        boolean samePassword = passwordHasher.matches(rawPassword, admin.get().getPasswordHash());
        if (sameEmail && samePassword) {
            return ResetAdminCredentialsResult.UNCHANGED;
        }
        if (!sameEmail) {
            userRepository.updateEmail(adminId.get(), normalized);
        }
        if (!samePassword) {
            userRepository.updatePasswordHash(adminId.get(), passwordHasher.hash(rawPassword));
        }
        loginAttemptPort.clearEmailLock(currentEmail);
        if (!sameEmail) {
            loginAttemptPort.clearEmailLock(normalized);
        }
        return ResetAdminCredentialsResult.RESET;
    }
}
