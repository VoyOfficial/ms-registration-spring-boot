package br.voy.infrastructure.config.security;

import java.nio.charset.StandardCharsets;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;

/**
 * Aborts startup when {@code JWT_HMAC_SECRET} is missing or shorter than 32 bytes. The value itself
 * is never written to the error or to a log.
 */
public class JwtHmacSecretEnvironmentPostProcessor implements EnvironmentPostProcessor {

    static final int MIN_BYTES = 32;

    static final String MESSAGE = "JWT_HMAC_SECRET is missing or shorter than 32 bytes";

    @Override
    public void postProcessEnvironment(
            ConfigurableEnvironment environment, SpringApplication application) {
        String secret = environment.getProperty("voy.security.jwt.hmac-secret", "");
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (secret.isBlank() || bytes.length < MIN_BYTES) {
            throw new IllegalStateException(MESSAGE);
        }
    }
}
