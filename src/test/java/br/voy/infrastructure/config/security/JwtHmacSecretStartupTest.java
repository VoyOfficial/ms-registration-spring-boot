package br.voy.infrastructure.config.security;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.MsRegistrationSpringBootApplication;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.mock.env.MockEnvironment;

class JwtHmacSecretStartupTest {

    @Test
    @DisplayName("A blank or short secret fails before the application context starts")
    void appFailsFastOnMissingOrShortSecret() {
        assertFails("");
        assertFails("short-secret");
        assertFails("1234567890123456789012345678901");
    }

    @Test
    @DisplayName("A 32-byte secret passes the startup check")
    void validSecretPassesTheCheck() {
        JwtHmacSecretEnvironmentPostProcessor processor =
                new JwtHmacSecretEnvironmentPostProcessor();
        MockEnvironment environment = new MockEnvironment();
        environment.setProperty("voy.security.jwt.hmac-secret", "voy-jwt-hmac-secret-test-32bytes");

        processor.postProcessEnvironment(environment, new SpringApplication());
    }

    private void assertFails(String secret) {
        SpringApplication application =
                new SpringApplication(MsRegistrationSpringBootApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        IllegalStateException thrown =
                assertThrows(
                        IllegalStateException.class,
                        () ->
                                application.run(
                                        "--voy.security.jwt.hmac-secret=" + secret,
                                        "--spring.main.banner-mode=off",
                                        "--spring.main.web-application-type=none"));
        assertTrue(messageOf(thrown).contains(JwtHmacSecretEnvironmentPostProcessor.MESSAGE));
        if (!secret.isBlank()) {
            assertFalse(messageOf(thrown).contains(secret));
        }
    }

    private String messageOf(Throwable thrown) {
        Throwable current = thrown;
        StringBuilder messages = new StringBuilder();
        while (current != null) {
            if (current.getMessage() != null) {
                messages.append(current.getMessage()).append('\n');
            }
            current = current.getCause();
        }
        return messages.toString();
    }
}
