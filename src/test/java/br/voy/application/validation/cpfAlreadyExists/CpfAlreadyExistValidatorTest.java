package br.voy.application.validation.cpfAlreadyExists;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.voy.UserDatas;
import br.voy.domain.repository.UserRepository;
import java.lang.annotation.Annotation;
import java.util.Optional;
import javax.validation.ConstraintValidatorContext;
import javax.validation.Payload;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CpfAlreadyExistValidatorTest {

    @Mock ConstraintValidatorContext context;

    @Mock UserRepository userRepository;

    CpfAlreadyExistValidator cpfAlreadyExistValidator;

    @BeforeEach
    void setUp() {
        this.cpfAlreadyExistValidator = new CpfAlreadyExistValidator(userRepository);
        this.cpfAlreadyExistValidator.initialize(createCpfAlreadyExistsAnnotation());
    }

    private CpfAlreadyExist createCpfAlreadyExistsAnnotation() {

        return new CpfAlreadyExist() {

            @Override
            public Class<? extends Annotation> annotationType() {
                return null;
            }

            @Override
            public String message() {
                return null;
            }

            @Override
            public Class<?>[] groups() {
                return new Class[0];
            }

            @Override
            public Class<? extends Payload>[] payload() {
                return new Class[0];
            }
        };
    }

    @Test
    @DisplayName("Must check if given cpf already exist and is it Valid - True")
    void mustToCheckIfGivenCpfAlreadyExistAndIsItValidTrue() {

        // scenario
        var cpf = UserDatas.CPF;

        when(userRepository.findByCpf(cpf)).thenReturn(Optional.empty());

        // action
        var cpfIsValid = cpfAlreadyExistValidator.isValid(cpf, context);

        // validation
        Assertions.assertTrue(cpfIsValid);
    }

    @Test
    @DisplayName("Must check if given cpf already exist and is it Valid - False")
    void mustToCheckIfGivenCpfAlreadyExistAndReturnFalse() {

        // scenario
        var cpf = UserDatas.CPF;

        when(userRepository.findByCpf(cpf)).thenReturn(Optional.of(UserDatas.makeAnUserDomain(1L)));

        // action
        var cpfIsValid = cpfAlreadyExistValidator.isValid(cpf, context);

        // validation
        Assertions.assertFalse(cpfIsValid);
    }

    @Test
    @DisplayName("Null CPF is valid and does not query the repository")
    void nullCpfIsValidAndDoesNotQueryRepository() {
        var cpfIsValid = cpfAlreadyExistValidator.isValid(null, context);

        Assertions.assertTrue(cpfIsValid);
        verify(userRepository, never()).findByCpf(any());
    }

    @Test
    @DisplayName("Blank CPF is valid and does not query the repository")
    void blankCpfIsValidAndDoesNotQueryRepository() {
        var cpfIsValid = cpfAlreadyExistValidator.isValid("   ", context);

        Assertions.assertTrue(cpfIsValid);
        verify(userRepository, never()).findByCpf(any());
    }
}
