package br.voy.domain.ports;

import java.util.OptionalLong;

public interface SignupAttemptPort {

    OptionalLong signupRetryAfterSeconds(String clientIp);

    OptionalLong consumeSignupAttempt(String clientIp);
}
