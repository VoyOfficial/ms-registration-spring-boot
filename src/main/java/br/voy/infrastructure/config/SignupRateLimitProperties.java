package br.voy.infrastructure.config;

import java.time.Duration;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "voy.security.signup-rate-limit")
public class SignupRateLimitProperties {

    private boolean enabled = true;

    @Min(1)
    private int ipMaxAttempts = 10;

    @NotNull
    @DurationMin(seconds = 1)
    private Duration window = Duration.ofMinutes(15);

    @NotNull
    @DurationMin(seconds = 1)
    private Duration lockout = Duration.ofMinutes(15);
}
