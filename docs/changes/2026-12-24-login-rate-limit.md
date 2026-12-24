# Login and signup rate limits

**Date**: 2026-12-24
**Type**: Security
**Files Changed**: `LoginService.java`, `UserRegistryService.java`, `AuthController.java`, `UserController.java`, `JdbcLoginAttemptAdapter.java`, `V46__login_attempt.sql`

## Problem

`POST /v1/auth/login` accepted unlimited email and password attempts. The 401 body stayed generic, but a client could still try passwords in series, including against unknown emails. Public signup had no IP cap.

## Solution

Failed logins increment Postgres counters keyed by normalized email and by client IP. After 5 email failures or 20 IP failures in 15 minutes, login returns 429 with `Retry-After` and the same body whether or not the email exists. The lock is checked before user lookup and bcrypt. A successful login deletes only that email counter.

```java
OptionalLong retryAfter = loginAttemptPort.loginRetryAfterSeconds(normalized, clientIp);
if (retryAfter.isPresent()) {
    throw new TooManyLoginAttemptsException(retryAfter.getAsLong());
}
```

The client IP is `CF-Connecting-IP` when that header is present and non-empty; otherwise `getRemoteAddr()`. The leftmost `X-Forwarded-For` value is ignored.

`POST /v1/users` uses a separate IP counter (`voy.security.signup-rate-limit.*`, default 10). HTTP 201 and 409 increment it. Validation 422 does not.

Increments use one `INSERT ... ON CONFLICT ... DO UPDATE ... RETURNING` per key. Counters live in `registration.login_attempt` from Flyway V46.

## Impact

Login and signup can answer 429. Defaults are configurable under `voy.security.login-rate-limit.*` and `voy.security.signup-rate-limit.*`. Status 200, generic 401, and 422 stay the same below the cap. Password policy from issue #75 is unchanged.

## Validation

`./mvnw clean verify` with `IT_DATASOURCE_*` pointing at migrated Postgres.

## References

Issue #73. Decisions A–G in `specs/73-login-rate-limit/plan.md`.
