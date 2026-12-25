package br.voy.domain.utils;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.domain.exception.WeakPasswordException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PasswordPolicyTest {

    @Test
    @DisplayName("A password that meets every rule is accepted")
    void acceptsAPasswordThatMeetsEveryRule() {
        assertTrue(PasswordPolicy.isSatisfied("Secret1!"));
        assertEquals(Optional.empty(), PasswordPolicy.firstViolation("Secret1!"));
    }

    @Test
    @DisplayName("Null and short passwords fail the minimum length")
    void rejectsNullAndShortPasswords() {
        assertEquals(
                Optional.of(PasswordPolicy.MIN_LENGTH_KEY), PasswordPolicy.firstViolation(null));
        assertEquals(
                Optional.of(PasswordPolicy.MIN_LENGTH_KEY),
                PasswordPolicy.firstViolation("Aa1!aaa"));
        assertFalse(PasswordPolicy.isSatisfied("Aa1!aaa"));
    }

    @Test
    @DisplayName("Passwords longer than 72 UTF-8 bytes fail the bcrypt limit")
    void rejectsPasswordsOverSeventyTwoBytes() {
        String seventyTwo = "Aa1!" + "b".repeat(68);
        String seventyThree = "Aa1!" + "b".repeat(69);
        String multiByte = "Aa1!" + "b".repeat(65) + "ééé";

        assertEquals(72, seventyTwo.getBytes(StandardCharsets.UTF_8).length);
        assertTrue(PasswordPolicy.isSatisfied(seventyTwo));
        assertEquals(
                Optional.of(PasswordPolicy.MAX_BYTES_KEY),
                PasswordPolicy.firstViolation(seventyThree));
        assertEquals(
                Optional.of(PasswordPolicy.MAX_BYTES_KEY),
                PasswordPolicy.firstViolation(multiByte));
    }

    @Test
    @DisplayName("Each missing character class reports its own rule")
    void reportsTheFirstMissingCharacterClass() {
        assertEquals(
                Optional.of(PasswordPolicy.UPPERCASE_KEY),
                PasswordPolicy.firstViolation("secret1!"));
        assertEquals(
                Optional.of(PasswordPolicy.LOWERCASE_KEY),
                PasswordPolicy.firstViolation("SECRET1!"));
        assertEquals(
                Optional.of(PasswordPolicy.DIGIT_KEY), PasswordPolicy.firstViolation("Secret!!"));
        assertEquals(
                Optional.of(PasswordPolicy.SPECIAL_KEY), PasswordPolicy.firstViolation("Secret12"));
    }

    @Test
    @DisplayName("requireSatisfied accepts a strong password and rejects a weak one")
    void requireSatisfiedThrowsOnTheFirstViolation() {
        assertDoesNotThrow(() -> PasswordPolicy.requireSatisfied("Secret1!"));
        WeakPasswordException raised =
                assertThrows(
                        WeakPasswordException.class,
                        () -> PasswordPolicy.requireSatisfied("SECRET1!"));
        assertEquals(PasswordPolicy.LOWERCASE_KEY, raised.getMessage());
    }
}
