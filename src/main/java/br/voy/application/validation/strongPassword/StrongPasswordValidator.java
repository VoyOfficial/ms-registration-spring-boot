package br.voy.application.validation.strongPassword;

import br.voy.domain.utils.PasswordPolicy;
import java.util.Optional;
import javax.validation.ConstraintValidator;
import javax.validation.ConstraintValidatorContext;

public class StrongPasswordValidator implements ConstraintValidator<StrongPassword, String> {

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null || value.isBlank()) {
            return true;
        }
        Optional<String> violation = PasswordPolicy.firstViolation(value);
        if (violation.isEmpty()) {
            return true;
        }
        if (context != null) {
            context.disableDefaultConstraintViolation();
            context.buildConstraintViolationWithTemplate("{" + violation.get() + "}")
                    .addConstraintViolation();
        }
        return false;
    }
}
