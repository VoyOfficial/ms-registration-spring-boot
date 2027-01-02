package br.voy.infrastructure.config.security;

import br.voy.domain.ports.CurrentUserPort;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.MessageSource;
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

    @Bean
    public FilterRegistrationBean<RequireUserAuthenticationFilter> requireUserAuthenticationFilter(
            CurrentUserPort currentUserPort,
            ObjectMapper objectMapper,
            MessageSource messageSource) {

        FilterRegistrationBean<RequireUserAuthenticationFilter> registration =
                new FilterRegistrationBean<>();
        registration.setFilter(
                new RequireUserAuthenticationFilter(currentUserPort, objectMapper, messageSource));
        registration.addUrlPatterns("/*");
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 40);
        registration.setName("requireUserAuthenticationFilter");
        return registration;
    }
}
