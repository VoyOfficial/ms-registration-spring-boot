package br.voy.infrastructure.config.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

@Configuration
public class JwtUserAuthenticationConfig {

    @Bean
    public FilterRegistrationBean<JwtUserAuthenticationFilter> jwtUserAuthenticationFilter(
            @Value("${voy.security.jwt.hmac-secret}") String hmacSecret,
            @Value("${voy.security.jwt.issuer:voy-ms-registration}") String issuer,
            @Value("${voy.security.jwt.audience:voy-app}") String audience) {

        FilterRegistrationBean<JwtUserAuthenticationFilter> registration =
                new FilterRegistrationBean<>();
        registration.setFilter(new JwtUserAuthenticationFilter(hmacSecret, issuer, audience));
        registration.addUrlPatterns("/*");
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 30);
        registration.setName("jwtUserAuthenticationFilter");
        return registration;
    }
}
