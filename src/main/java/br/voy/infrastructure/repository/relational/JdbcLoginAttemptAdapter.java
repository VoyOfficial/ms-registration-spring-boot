package br.voy.infrastructure.repository.relational;

import br.voy.domain.ports.LoginAttemptPort;
import br.voy.infrastructure.config.LoginRateLimitProperties;
import br.voy.infrastructure.config.SignupRateLimitProperties;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.OptionalLong;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JdbcLoginAttemptAdapter implements LoginAttemptPort {

    private static final String SCOPE_EMAIL = "EMAIL";
    private static final String SCOPE_IP = "IP";
    private static final String SCOPE_SIGNUP_IP = "SIGNUP_IP";

    private static final String LOCKED_UNTIL =
            "SELECT locked_until FROM registration.login_attempt "
                    + "WHERE scope = ? AND attempt_key = ? AND locked_until IS NOT NULL "
                    + "AND locked_until > NOW()";

    private static final String UPSERT =
            "INSERT INTO registration.login_attempt "
                    + "(scope, attempt_key, failure_count, window_started_at, locked_until) "
                    + "VALUES (?, ?, 1, NOW(), CASE WHEN 1 >= ? THEN NOW() + (? * INTERVAL '1 second') ELSE NULL END) "
                    + "ON CONFLICT (scope, attempt_key) DO UPDATE SET "
                    + "failure_count = CASE "
                    + "WHEN registration.login_attempt.locked_until IS NOT NULL "
                    + "AND registration.login_attempt.locked_until <= NOW() THEN 1 "
                    + "WHEN registration.login_attempt.window_started_at + (? * INTERVAL '1 second') <= NOW() THEN 1 "
                    + "ELSE registration.login_attempt.failure_count + 1 END, "
                    + "window_started_at = CASE "
                    + "WHEN registration.login_attempt.locked_until IS NOT NULL "
                    + "AND registration.login_attempt.locked_until > NOW() "
                    + "THEN registration.login_attempt.window_started_at "
                    + "WHEN registration.login_attempt.locked_until IS NOT NULL "
                    + "AND registration.login_attempt.locked_until <= NOW() THEN NOW() "
                    + "WHEN registration.login_attempt.window_started_at + (? * INTERVAL '1 second') <= NOW() THEN NOW() "
                    + "ELSE registration.login_attempt.window_started_at END, "
                    + "locked_until = CASE "
                    + "WHEN registration.login_attempt.locked_until IS NOT NULL "
                    + "AND registration.login_attempt.locked_until > NOW() "
                    + "THEN registration.login_attempt.locked_until "
                    + "WHEN (CASE "
                    + "WHEN registration.login_attempt.locked_until IS NOT NULL "
                    + "AND registration.login_attempt.locked_until <= NOW() THEN 1 "
                    + "WHEN registration.login_attempt.window_started_at + (? * INTERVAL '1 second') <= NOW() THEN 1 "
                    + "ELSE registration.login_attempt.failure_count + 1 END) >= ? "
                    + "THEN NOW() + (? * INTERVAL '1 second') ELSE NULL END "
                    + "RETURNING failure_count, locked_until";

    private static final String RESET_EMAIL =
            "DELETE FROM registration.login_attempt WHERE scope = ? AND attempt_key = ?";

    private static final String PURGE_EXPIRED =
            "DELETE FROM registration.login_attempt WHERE scope = ? AND attempt_key = ? "
                    + "AND locked_until IS NOT NULL AND locked_until <= NOW()";

    private final JdbcTemplate jdbcTemplate;
    private final LoginRateLimitProperties loginProperties;
    private final SignupRateLimitProperties signupProperties;

    public JdbcLoginAttemptAdapter(
            JdbcTemplate jdbcTemplate,
            LoginRateLimitProperties loginProperties,
            SignupRateLimitProperties signupProperties) {
        this.jdbcTemplate = jdbcTemplate;
        this.loginProperties = loginProperties;
        this.signupProperties = signupProperties;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public OptionalLong loginRetryAfterSeconds(String email, String clientIp) {
        if (!loginProperties.isEnabled()) {
            return OptionalLong.empty();
        }
        purgeExpired(SCOPE_EMAIL, email);
        purgeExpired(SCOPE_IP, clientIp);
        OptionalLong emailLock = retryAfter(SCOPE_EMAIL, email);
        OptionalLong ipLock = retryAfter(SCOPE_IP, clientIp);
        if (emailLock.isEmpty()) {
            return ipLock;
        }
        if (ipLock.isEmpty()) {
            return emailLock;
        }
        return OptionalLong.of(Math.max(emailLock.getAsLong(), ipLock.getAsLong()));
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordLoginFailure(String email, String clientIp) {
        if (!loginProperties.isEnabled()) {
            return;
        }
        increment(
                SCOPE_EMAIL,
                email,
                loginProperties.getEmailMaxFailures(),
                loginProperties.getWindow(),
                loginProperties.getLockout());
        increment(
                SCOPE_IP,
                clientIp,
                loginProperties.getIpMaxFailures(),
                loginProperties.getWindow(),
                loginProperties.getLockout());
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void resetEmail(String email) {
        if (!loginProperties.isEnabled()) {
            return;
        }
        jdbcTemplate.update(RESET_EMAIL, SCOPE_EMAIL, email);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public OptionalLong signupRetryAfterSeconds(String clientIp) {
        if (!signupProperties.isEnabled()) {
            return OptionalLong.empty();
        }
        purgeExpired(SCOPE_SIGNUP_IP, clientIp);
        return retryAfter(SCOPE_SIGNUP_IP, clientIp);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordSignupAttempt(String clientIp) {
        if (!signupProperties.isEnabled()) {
            return;
        }
        increment(
                SCOPE_SIGNUP_IP,
                clientIp,
                signupProperties.getIpMaxAttempts(),
                signupProperties.getWindow(),
                signupProperties.getLockout());
    }

    private void increment(String scope, String key, int max, Duration window, Duration lockout) {
        long windowSeconds = seconds(window);
        long lockoutSeconds = seconds(lockout);
        jdbcTemplate.query(
                UPSERT,
                (rows, index) -> rows.getInt("failure_count"),
                scope,
                key,
                max,
                lockoutSeconds,
                windowSeconds,
                windowSeconds,
                windowSeconds,
                max,
                lockoutSeconds);
    }

    private OptionalLong retryAfter(String scope, String key) {
        List<Timestamp> locked =
                jdbcTemplate.query(LOCKED_UNTIL, (rows, index) -> rows.getTimestamp(1), scope, key);
        if (locked.isEmpty() || locked.get(0) == null) {
            return OptionalLong.empty();
        }
        long remaining = Duration.between(Instant.now(), locked.get(0).toInstant()).getSeconds();
        return OptionalLong.of(Math.max(1L, remaining));
    }

    private void purgeExpired(String scope, String key) {
        jdbcTemplate.update(PURGE_EXPIRED, scope, key);
    }

    private static long seconds(Duration duration) {
        if (duration == null || duration.isZero() || duration.isNegative()) {
            return 1L;
        }
        return Math.max(1L, duration.getSeconds());
    }
}
