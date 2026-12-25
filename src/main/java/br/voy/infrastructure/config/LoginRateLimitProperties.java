package br.voy.infrastructure.config;

import javax.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "voy.security.login-rate-limit")
public class LoginRateLimitProperties extends RateLimitWindowProperties {

    @Min(1)
    private int emailMaxFailures = 5;

    @Min(1)
    private int ipMaxFailures = 20;
}
