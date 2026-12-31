package br.voy.infrastructure.repository.relational;

import br.voy.domain.ports.LoginAttemptPort;
import br.voy.domain.ports.SignupAttemptPort;
import br.voy.infrastructure.config.LoginRateLimitProperties;
import br.voy.infrastructure.config.SignupRateLimitProperties;
import java.time.Duration;
import java.util.List;
import java.util.OptionalLong;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JdbcLoginAttemptAdapter implements LoginAttemptPort, SignupAttemptPort {

    private static final String SCOPE_EMAIL = "EMAIL";
    private static final String SCOPE_IP = "IP";
    private static final String SCOPE_SIGNUP_IP = "SIGNUP_IP";
    private static final int PURGE_LIMIT = 100;

    private static final String RETRY_AFTER =
            "SELECT GREATEST(1, CEIL(EXTRACT(EPOCH FROM (locked_until - NOW())))) "
                    + "FROM registration.login_attempt "
                    + "WHERE scope = ? AND attempt_key = ? AND locked_until IS NOT NULL "
                    + "AND locked_until > NOW()";

    private static final String UPSERT =
            "INSERT INTO registration.login_attempt AS current_row "
                    + "(scope, attempt_key, failure_count, window_started_at, locked_until) "
                    + "VALUES (?, ?, 1, NOW(), CASE WHEN 1 >= ? THEN NOW() + (? * INTERVAL '1 second') ELSE NULL END) "
                    + "ON CONFLICT (scope, attempt_key) DO UPDATE SET "
                    + "failure_count = CASE "
                    + "WHEN current_row.locked_until IS NOT NULL AND current_row.locked_until <= NOW() THEN 1 "
                    + "WHEN current_row.window_started_at + (? * INTERVAL '1 second') <= NOW() THEN 1 "
                    + "ELSE current_row.failure_count + 1 END, "
                    + "window_started_at = CASE "
                    + "WHEN current_row.locked_until IS NOT NULL AND current_row.locked_until > NOW() "
                    + "THEN current_row.window_started_at "
                    + "WHEN current_row.locked_until IS NOT NULL AND current_row.locked_until <= NOW() THEN NOW() "
                    + "WHEN current_row.window_started_at + (? * INTERVAL '1 second') <= NOW() THEN NOW() "
                    + "ELSE current_row.window_started_at END, "
                    + "locked_until = CASE "
                    + "WHEN current_row.locked_until IS NOT NULL AND current_row.locked_until > NOW() "
                    + "THEN current_row.locked_until "
                    + "WHEN (CASE "
                    + "WHEN current_row.locked_until IS NOT NULL AND current_row.locked_until <= NOW() THEN 1 "
                    + "WHEN current_row.window_started_at + (? * INTERVAL '1 second') <= NOW() THEN 1 "
                    + "ELSE current_row.failure_count + 1 END) >= ? "
                    + "THEN NOW() + (? * INTERVAL '1 second') ELSE NULL END "
                    + "RETURNING failure_count";

    private static final String RESET_EMAIL =
            "DELETE FROM registration.login_attempt WHERE scope = ? AND attempt_key = ? "
                    + "AND (locked_until IS NULL OR locked_until <= NOW())";

    private static final String CLEAR_EMAIL_LOCK =
            "DELETE FROM registration.login_attempt WHERE scope = ? AND attempt_key = ?";

    private static final String PURGE_EXPIRED_LOCKS =
            "DELETE FROM registration.login_attempt WHERE ctid IN ("
                    + "SELECT ctid FROM registration.login_attempt "
                    + "WHERE locked_until IS NOT NULL AND locked_until <= NOW() LIMIT ?)";

    private static final String PURGE_EXPIRED_LOGIN_WINDOWS =
            "DELETE FROM registration.login_attempt WHERE ctid IN ("
                    + "SELECT ctid FROM registration.login_attempt "
                    + "WHERE locked_until IS NULL AND scope IN ('EMAIL', 'IP') "
                    + "AND window_started_at + (? * INTERVAL '1 second') <= NOW() LIMIT ?)";

    private static final String PURGE_EXPIRED_SIGNUP_WINDOWS =
            "DELETE FROM registration.login_attempt WHERE ctid IN ("
                    + "SELECT ctid FROM registration.login_attempt "
                    + "WHERE locked_until IS NULL AND scope = 'SIGNUP_IP' "
                    + "AND window_started_at + (? * INTERVAL '1 second') <= NOW() LIMIT ?)";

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
        purgeExpiredRows();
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
        purgeExpiredRows();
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
    public void clearEmailLock(String email) {
        if (email == null || email.isBlank()) {
            return;
        }
        jdbcTemplate.update(CLEAR_EMAIL_LOCK, SCOPE_EMAIL, email);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public OptionalLong signupRetryAfterSeconds(String clientIp) {
        if (!signupProperties.isEnabled()) {
            return OptionalLong.empty();
        }
        purgeExpiredRows();
        return retryAfter(SCOPE_SIGNUP_IP, clientIp);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public OptionalLong consumeSignupAttempt(String clientIp) {
        if (!signupProperties.isEnabled()) {
            return OptionalLong.empty();
        }
        purgeExpiredRows();
        OptionalLong locked = retryAfter(SCOPE_SIGNUP_IP, clientIp);
        if (locked.isPresent()) {
            return locked;
        }
        int count =
                increment(
                        SCOPE_SIGNUP_IP,
                        clientIp,
                        signupProperties.getIpMaxAttempts(),
                        signupProperties.getWindow(),
                        signupProperties.getLockout());
        if (count > signupProperties.getIpMaxAttempts()) {
            OptionalLong retryAfter = retryAfter(SCOPE_SIGNUP_IP, clientIp);
            return retryAfter.isPresent()
                    ? retryAfter
                    : OptionalLong.of(seconds(signupProperties.getLockout()));
        }
        return OptionalLong.empty();
    }

    private int increment(String scope, String key, int max, Duration window, Duration lockout) {
        long windowSeconds = seconds(window);
        long lockoutSeconds = seconds(lockout);
        List<Integer> counts =
                jdbcTemplate.query(
                        UPSERT,
                        (rows, index) -> rows.getInt(1),
                        scope,
                        key,
                        max,
                        lockoutSeconds,
                        windowSeconds,
                        windowSeconds,
                        windowSeconds,
                        max,
                        lockoutSeconds);
        return counts.isEmpty() ? 0 : counts.get(0);
    }

    private OptionalLong retryAfter(String scope, String key) {
        List<Long> remaining =
                jdbcTemplate.query(RETRY_AFTER, (rows, index) -> rows.getLong(1), scope, key);
        if (remaining.isEmpty()) {
            return OptionalLong.empty();
        }
        return OptionalLong.of(Math.max(1L, remaining.get(0)));
    }

    private void purgeExpiredRows() {
        jdbcTemplate.update(PURGE_EXPIRED_LOCKS, PURGE_LIMIT);
        jdbcTemplate.update(
                PURGE_EXPIRED_LOGIN_WINDOWS, seconds(loginProperties.getWindow()), PURGE_LIMIT);
        jdbcTemplate.update(
                PURGE_EXPIRED_SIGNUP_WINDOWS, seconds(signupProperties.getWindow()), PURGE_LIMIT);
    }

    private static long seconds(Duration duration) {
        return duration.getSeconds();
    }
}
