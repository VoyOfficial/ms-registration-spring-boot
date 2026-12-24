package br.voy.application.controller;

import br.voy.MsRegistrationSpringBootApplication;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

final class RateLimitItSupport {

    private RateLimitItSupport() {}

    static ConfigurableApplicationContext start(Map<String, Object> extra) {
        String url = PostgresItSupport.mainUrl();
        String username = PostgresItSupport.resolve("${IT_DATASOURCE_USERNAME}");
        String password = PostgresItSupport.resolve("${IT_DATASOURCE_PASSWORD}");
        List<String> args = new ArrayList<>();
        args.add("--server.port=0");
        args.add("--management.server.port=0");
        args.add("--spring.datasource.url=" + url);
        args.add("--spring.datasource.username=" + username);
        args.add("--spring.datasource.password=" + password);
        args.add("--spring.datasource.driver-class-name=org.postgresql.Driver");
        args.add("--spring.flyway.url=" + url);
        args.add("--spring.flyway.user=" + username);
        args.add("--spring.flyway.password=" + password);
        args.add("--spring.flyway.enabled=true");
        args.add("--spring.jpa.hibernate.ddl-auto=none");
        args.add("--spring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect");
        args.add("--voy.security.require-api-token=false");
        args.add("--voy.security.jwt.hmac-secret=voy-jwt-hmac-secret-test-32bytes");
        args.add("--voy.security.admin.email=admin@voy.test");
        args.add("--voy.security.admin.initial-password=admin-initial-password");
        args.add("--voy.jobs.enabled=false");
        args.add(
                "--spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.groovy.template.GroovyTemplateAutoConfiguration");
        extra.forEach((key, value) -> args.add("--" + key + "=" + value));
        SpringApplication application =
                new SpringApplication(MsRegistrationSpringBootApplication.class);
        application.setWebApplicationType(WebApplicationType.SERVLET);
        return application.run(args.toArray(String[]::new));
    }

    static ResponseEntity<String> login(
            ConfigurableApplicationContext context,
            String email,
            String password,
            String clientIp) {
        int port = context.getEnvironment().getProperty("local.server.port", Integer.class, 0);
        TestRestTemplate rest = new TestRestTemplate();
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (clientIp != null) {
            headers.add("CF-Connecting-IP", clientIp);
        }
        return rest.postForEntity(
                "http://127.0.0.1:" + port + "/api/registration/v1/auth/login",
                new HttpEntity<>(
                        "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}", headers),
                String.class);
    }
}
