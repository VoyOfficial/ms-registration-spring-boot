# Admin password reset when login diverges from ADMIN_INITIAL_PASSWORD

**Date**: 2026-12-31
**Type**: Security
**Files Changed**: `AdminBootstrap.java`, `ResetAdminCredentialsService.java`, `LoginAttemptPort.java`, `JdbcLoginAttemptAdapter.java`, `UserRepository.java`, `RoleRepository.java`

## Problem

`POST /v1/auth/login` with `ADMIN_EMAIL` and `ADMIN_INITIAL_PASSWORD` returned 401 in production. `AdminBootstrap` creates the admin only when the email is new and no ADMIN role exists. A later change to those variables left the stored hash or email untouched, and there was no reset path.

## Solution

`ADMIN_PASSWORD_RESET=true` makes startup realign the single ADMIN user. The reset applies `PasswordPolicy`, refuses an email owned by another user, and skips a rewrite when the email and password already match. A credential write deletes the EMAIL `login_attempt` row even when `locked_until` is still in the future. `resetEmail` is unchanged and still leaves a live EMAIL lock. The IP counter is not cleared.

```java
if (passwordReset) {
    ResetAdminCredentialsResult result =
            resetAdminCredentialsUseCase.reset(email, initialPassword);
    logReset(result);
    if (result != ResetAdminCredentialsResult.NO_ADMIN) {
        return;
    }
}
```

Logs stay on `AdminBootstrap` as `ADMIN BOOTSTRAP - ...` and do not include email, password, or hash.

## Impact

With the flag off, bootstrap stays create-only. With the flag on, login with the configured admin credentials returns 200 after restart. No schema change. The login 200 body is unchanged.

## Validation

```bash
IT_DATASOURCE_URL=jdbc:postgresql://localhost:5432/voy_nearby_v2_it \
IT_DATASOURCE_NO_ADMIN_URL=jdbc:postgresql://localhost:5432/voy_login_noadmin \
IT_DATASOURCE_USERNAME=postgres \
IT_DATASOURCE_PASSWORD=password \
./mvnw clean verify
```

BUILD SUCCESS. Surefire 579 tests, 0 failures, 0 errors, 0 skipped. Failsafe 74 tests, 0 failures, 0 errors, 2 skipped.

## References

- Issue 83
- Related: Issue 72, Issue 73, Issue 75
