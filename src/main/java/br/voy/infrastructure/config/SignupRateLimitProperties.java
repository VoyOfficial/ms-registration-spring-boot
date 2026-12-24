package br.voy.infrastructure.config;

import java.time.Duration;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "voy.security.signup-rate-limit")
public class SignupRateLimitProperties {

    private boolean enabled = true;

    private int ipMaxAttempts = 10;

    private Duration window = Duration.ofMinutes(15);

    private Duration lockout = Duration.ofMinutes(15);
}
