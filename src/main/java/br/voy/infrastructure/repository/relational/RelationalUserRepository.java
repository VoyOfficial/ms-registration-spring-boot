package br.voy.infrastructure.repository.relational;

import static java.util.Objects.isNull;

import br.voy.domain.entity.User;
import br.voy.domain.exception.EmailAlreadyExistsException;
import br.voy.domain.exception.InvalidUserException;
import br.voy.domain.repository.UserRepository;
import br.voy.infrastructure.model.UserModel;
import br.voy.infrastructure.repository.jpa.UserJpaRepository;
import java.util.Locale;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class RelationalUserRepository implements UserRepository {

    private final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Autowired private UserJpaRepository jpaRepository;

    @Autowired private JdbcTemplate jdbcTemplate;

    @Override
    @Transactional
    public User saveUser(User userDomain) {

        userIsValid(userDomain);

        logger.info("RELATIONAL USER REPOSITORY - SAVE USER");

        var userModel = new UserModel(userDomain);

        try {
            userModel = jpaRepository.save(userModel);
        } catch (DataIntegrityViolationException ex) {
            if (isEmailConflict(ex)) {
                throw new EmailAlreadyExistsException();
            }
            throw ex;
        }

        logger.info(
                "RELATIONAL USER REPOSITORY - REGISTERED USER - User ID: {}", userModel.getId());

        return userModel.toDomain();
    }

    @Override
    public Optional<User> findById(Long userId) {

        logger.info("RELATIONAL USER REPOSITORY - FIND BY ID - User ID: {}", userId);

        var optionalUserModel = jpaRepository.findById(userId);

        if (optionalUserModel.isPresent()) {

            var userModel = optionalUserModel.get();

            logger.info("RELATIONAL USER REPOSITORY - FIND BY ID - ID: {}", userId);

            return Optional.of(userModel.toDomain());
        }

        logger.info("RELATIONAL USER REPOSITORY - FIND BY ID - USER NOT FOUND - ID : {}", userId);

        return Optional.empty();
    }

    @Override
    public Optional<User> findByCpf(String cpf) {

        logger.info("RELATIONAL USER REPOSITORY - FIND BY CPF");

        var optionalUserModel = jpaRepository.findByCpf(cpf);

        if (optionalUserModel.isPresent()) {
            var userModel = optionalUserModel.get();

            logger.info(
                    "RELATIONAL USER REPOSITORY - FIND BY CPF - USER FOUND - ID: {}",
                    userModel.getId());

            return Optional.of(userModel.toDomain());
        }

        logger.info("RELATIONAL USER REPOSITORY - FIND BY CPF - USER NOT FOUND");

        return Optional.empty();
    }

    @Override
    public Optional<User> findByEmail(String email) {

        logger.info("RELATIONAL USER REPOSITORY - FIND BY EMAIL");

        if (isNull(email) || email.isBlank()) {
            return Optional.empty();
        }

        return jpaRepository.findByEmail(email).map(UserModel::toDomain);
    }

    @Override
    @Transactional
    public void updateEmail(Long userId, String email) {
        try {
            jdbcTemplate.update(
                    "UPDATE registration.\"user\" SET email = ? WHERE id = ?", email, userId);
        } catch (DataIntegrityViolationException ex) {
            if (isEmailConflict(ex)) {
                throw new EmailAlreadyExistsException();
            }
            throw ex;
        }
    }

    @Override
    @Transactional
    public void updatePasswordHash(Long userId, String passwordHash) {
        jdbcTemplate.update(
                "UPDATE registration.\"user\" SET password_hash = ? WHERE id = ?",
                passwordHash,
                userId);
    }

    private void userIsValid(User userDomain) {
        boolean isValid =
                isNull(userDomain)
                        || isNull(userDomain.getEmail())
                        || userDomain.getEmail().isBlank();

        if (isValid) {
            throw new InvalidUserException();
        }
    }

    private boolean isEmailConflict(DataIntegrityViolationException ex) {
        Throwable cause = ex;
        while (cause != null) {
            String message = cause.getMessage();
            if (message != null && message.toLowerCase(Locale.ROOT).contains("email")) {
                return true;
            }
            cause = cause.getCause();
        }
        return false;
    }
}
