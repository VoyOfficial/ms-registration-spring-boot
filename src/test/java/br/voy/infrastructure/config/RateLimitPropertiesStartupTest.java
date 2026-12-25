package br.voy.infrastructure.config;

import static org.junit.jupiter.api.Assertions.assertThrows;

import br.voy.MsRegistrationSpringBootApplication;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;

class RateLimitPropertiesStartupTest {

    @Test
    void zeroLoginWindowFailsStartup() {
        SpringApplication application =
                new SpringApplication(MsRegistrationSpringBootApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        assertThrows(
                Exception.class,
                () ->
                        application.run(
                                "--voy.security.login-rate-limit.window=0s",
                                "--voy.security.jwt.hmac-secret=voy-jwt-hmac-secret-test-32bytes",
                                "--voy.security.pagination.secret-key=voy-pagination-secret-test-2024",
                                "--spring.flyway.enabled=false",
                                "--spring.datasource.url=jdbc:h2:mem:ratelimit_startup;DB_CLOSE_DELAY=-1;INIT=CREATE SCHEMA IF NOT EXISTS registration",
                                "--spring.datasource.driver-class-name=org.h2.Driver",
                                "--spring.datasource.username=sa",
                                "--spring.datasource.password=",
                                "--spring.jpa.hibernate.ddl-auto=create-drop"));
    }
}
