package br.voy.application.validation.strongPassword;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import javax.validation.ConstraintValidatorContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class StrongPasswordValidatorTest {

    private StrongPasswordValidator validator;
    private ConstraintValidatorContext context;
    private ConstraintValidatorContext.ConstraintViolationBuilder builder;

    @BeforeEach
    void setUp() {
        validator = new StrongPasswordValidator();
        context = mock(ConstraintValidatorContext.class);
        builder = mock(ConstraintValidatorContext.ConstraintViolationBuilder.class);
        when(context.buildConstraintViolationWithTemplate(anyString())).thenReturn(builder);
    }

    @Test
    @DisplayName("Blank values stay valid so NotBlank can report them")
    void blankValuesAreLeftToNotBlank() {
        assertTrue(validator.isValid(null, context));
        assertTrue(validator.isValid("   ", context));
    }

    @Test
    @DisplayName("A password that meets the policy is valid")
    void acceptsAStrongPassword() {
        assertTrue(validator.isValid("Secret1!", context));
    }

    @Test
    @DisplayName("A weak password is invalid and names the failed rule")
    void rejectsAWeakPasswordWithTheFailedRule() {
        assertFalse(validator.isValid("secret-pass", context));
        verify(context).disableDefaultConstraintViolation();
        verify(context).buildConstraintViolationWithTemplate("{error.auth.password.uppercase}");
    }
}
