package br.voy.infrastructure.config;

import java.time.Duration;
import javax.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.validator.constraints.time.DurationMin;

@Getter
@Setter
public class RateLimitWindowProperties {

    private boolean enabled = true;

    @NotNull
    @DurationMin(seconds = 1)
    private Duration window = Duration.ofMinutes(15);

    @NotNull
    @DurationMin(seconds = 1)
    private Duration lockout = Duration.ofMinutes(15);
}
