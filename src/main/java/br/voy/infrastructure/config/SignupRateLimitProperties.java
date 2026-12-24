package br.voy.infrastructure.config;

import javax.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "voy.security.signup-rate-limit")
public class SignupRateLimitProperties extends RateLimitWindowProperties {

    @Min(1)
    private int ipMaxAttempts = 10;
}
