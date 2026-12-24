package br.voy.domain.utils;

import br.voy.domain.exception.WeakPasswordException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

public final class PasswordPolicy {

    public static final int MIN_CHARACTERS = 8;

    public static final int MAX_BYTES = 72;

    public static final String MIN_LENGTH_KEY = "error.auth.password.min.length";

    public static final String MAX_BYTES_KEY = "error.auth.password.max.bytes";

    public static final String UPPERCASE_KEY = "error.auth.password.uppercase";

    public static final String LOWERCASE_KEY = "error.auth.password.lowercase";

    public static final String DIGIT_KEY = "error.auth.password.digit";

    public static final String SPECIAL_KEY = "error.auth.password.special";

    private PasswordPolicy() {}

    public static Optional<String> firstViolation(String password) {
        if (password == null || password.codePointCount(0, password.length()) < MIN_CHARACTERS) {
            return Optional.of(MIN_LENGTH_KEY);
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            return Optional.of(MAX_BYTES_KEY);
        }
        boolean upper = false;
        boolean lower = false;
        boolean digit = false;
        boolean special = false;
        for (int index = 0; index < password.length(); ) {
            int codePoint = password.codePointAt(index);
            if (Character.isUpperCase(codePoint)) {
                upper = true;
            } else if (Character.isLowerCase(codePoint)) {
                lower = true;
            } else if (Character.isDigit(codePoint)) {
                digit = true;
            } else if (!Character.isLetterOrDigit(codePoint)) {
                special = true;
            }
            index += Character.charCount(codePoint);
        }
        if (!upper) {
            return Optional.of(UPPERCASE_KEY);
        }
        if (!lower) {
            return Optional.of(LOWERCASE_KEY);
        }
        if (!digit) {
            return Optional.of(DIGIT_KEY);
        }
        if (!special) {
            return Optional.of(SPECIAL_KEY);
        }
        return Optional.empty();
    }

    public static boolean isSatisfied(String password) {
        return firstViolation(password).isEmpty();
    }

    public static void requireSatisfied(String password) {
        firstViolation(password)
                .ifPresent(
                        key -> {
                            throw new WeakPasswordException(key);
                        });
    }
}
