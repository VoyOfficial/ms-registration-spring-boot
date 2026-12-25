# Strong password policy on signup, curator create, and admin bootstrap

**Date**: 2026-12-24
**Type**: Feature
**Files Changed**: `PasswordPolicy.java`, `StrongPassword.java`, `UserRequest.java`, `CreateCuratorRequest.java`, `AdminBootstrap.java`, `UserRegistryService.java`, `CreateCuratorService.java`

## Problem

Issue 72 stored passwords as bcrypt hashes, but signup, curator creation, and `ADMIN_INITIAL_PASSWORD` accepted weak values such as `secret-pass`. A leftover weak bootstrap password also had to avoid creating an admin.

## Solution

`PasswordPolicy` is the single rule: at least 8 characters, at most 72 UTF-8 bytes, and one uppercase letter, lowercase letter, digit, and special character. `@StrongPassword` applies it on `POST /v1/users` and `POST /v1/admin/curators` and returns 422 with the failed rule. `PasswordPolicy.requireSatisfied` is used by `UserRegistryService` and `CreateCuratorService`. `AdminBootstrap` checks the policy only when no admin exists yet; a weak `ADMIN_INITIAL_PASSWORD` then skips creation and logs a warning without the value.

Example: `SECRET1!` fails with `Password must contain at least 1 lowercase letter`.

## Impact

New passwords on those two endpoints and a first-time admin bootstrap must meet the rule. `POST /v1/auth/login` still accepts a stored hash of a legacy weak password. No schema change.

## Validation

```bash
IT_DATASOURCE_URL=jdbc:postgresql://localhost:5432/voy_nearby_v2_it \
IT_DATASOURCE_NO_ADMIN_URL=jdbc:postgresql://localhost:5432/voy_login_noadmin \
IT_DATASOURCE_USERNAME=postgres \
IT_DATASOURCE_PASSWORD=password \
./mvnw clean verify
```

Result after merging `develop` (`1e38ec8`, issue 73) and lean-checks on `17d9a66`: BUILD SUCCESS. Surefire 575 tests, 0 failures, 0 errors, 0 skipped. Failsafe 60 tests, 0 failures, 0 errors, 2 skipped. Weak-password 422 on `POST /v1/users` does not consume the signup IP cap.

## References

- Issue 75
- Related: Issue 72
