# Login and signup rate limits

**Date**: 2026-12-24
**Type**: Security
**Files Changed**: `LoginService.java`, `UserRegistryService.java`, `AuthController.java`, `UserController.java`, `JdbcLoginAttemptAdapter.java`, `V46__login_attempt.sql`

## Problem

`POST /v1/auth/login` accepted unlimited email and password attempts. The 401 body stayed generic, but a client could still try passwords in series, including against unknown emails. Public signup had no IP cap.
    10|
## Solution

Failed logins increment Postgres counters keyed by normalized email and by client IP. After 5 email failures or 20 IP failures in 15 minutes, login returns 429 with `Retry-After` and the same body whether or not the email exists. The lock is checked before user lookup and bcrypt. A successful login deletes only that email counter, and only when the email is not currently locked. After a correct password the lock is checked again before the JWT is issued.

```java
OptionalLong retryAfter = loginAttemptPort.loginRetryAfterSeconds(normalized, clientIp);
if (retryAfter.isPresent()) {
    throw new TooManyLoginAttemptsException(retryAfter.getAsLong());
}
    20|```

The client IP is `CF-Connecting-IP` when that header is a single IPv4 or IPv6 literal, including IPv4-mapped IPv6 such as `::ffff:203.0.113.10`; otherwise `getRemoteAddr()`. The leftmost `X-Forwarded-For` value is ignored. The origin must be reachable only through the Cloudflare/Render edge, because `CF-Connecting-IP` is trusted.

`POST /v1/users` uses a separate IP counter (`voy.security.signup-rate-limit.*`, default 10). The attempt is consumed with the atomic upsert before the user is created. HTTP 201 and 409 count. Validation 422 does not.

Increments use one `INSERT ... ON CONFLICT ... DO UPDATE ... RETURNING` per key. Counters live in `registration.login_attempt` from Flyway V46, with `timestamptz` windows and `Retry-After` computed in SQL from `NOW()`. Expired locks and expired unlocked windows are deleted in a bounded purge on write.

## Impact

    30|Login and signup can answer 429. Defaults are configurable under `voy.security.login-rate-limit.*` and `voy.security.signup-rate-limit.*`. Invalid window or lockout durations fail startup. Status 200, generic 401, and 422 stay the same below the cap. Password policy from issue #75 is unchanged.

## Validation

`./mvnw clean verify` with `IT_DATASOURCE_*` pointing at migrated Postgres: Surefire 563 tests, Failsafe 52 tests, 2 skipped. BUILD SUCCESS.

## References

Issue #73. Decisions A–G in `specs/73-login-rate-limit/plan.md`.
