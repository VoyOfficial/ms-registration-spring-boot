package br.voy.infrastructure.config;

import java.time.Duration;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "voy.security.login-rate-limit")
public class LoginRateLimitProperties {

    private boolean enabled = true;

    private int emailMaxFailures = 5;

    private int ipMaxFailures = 20;

    private Duration window = Duration.ofMinutes(15);

    private Duration lockout = Duration.ofMinutes(15);
}
