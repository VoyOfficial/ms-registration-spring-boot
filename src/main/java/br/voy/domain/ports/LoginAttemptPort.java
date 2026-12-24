package br.voy.domain.ports;

import java.util.OptionalLong;

public interface LoginAttemptPort {

    OptionalLong loginRetryAfterSeconds(String email, String clientIp);

    void recordLoginFailure(String email, String clientIp);

    void resetEmail(String email);

    OptionalLong signupRetryAfterSeconds(String clientIp);

    void recordSignupAttempt(String clientIp);
}
