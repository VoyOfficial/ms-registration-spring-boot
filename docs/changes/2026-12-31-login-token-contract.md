# Login token contract

**Date**: 2026-12-31
**Type**: Auth / HTTP contract
**Files Changed**: `AuthController.java`, `LoginResponse.java`, `OpenApiConfig.java`, `README.md`, `docs/remote-deploy.md`

## Problem

QA against production saw `POST /v1/auth/login` return the one-hour JWT in body field `token` and no `X-User-Token` response header. Issue #72 decided that later calls send the user JWT in request header `X-User-Token`, and that login returns the JWT that those calls reuse. The short phrase "token in `X-User-Token`" was read as a login response header.

## Solution

Login 200 still returns `{ "token": "<jwt>" }`. `AuthController` still answers with `LoginResponse`. OpenAPI, README, and the mobile handoff now say the two steps without the shortcut: read `token` from the body, then send that value in request header `X-User-Token`. `Authorization: Bearer` stays the API access token.

```java
return ResponseEntity.ok(new LoginResponse(token));
```

## Impact

Clients keep reading the body. Request authentication stays on `X-User-Token`. Login 401, 422, and 429 still omit the JWT. No schema change. Admin password reset (#83) and 401-before-422 (#88) stay out of this change.

## Validation

`./mvnw clean verify` with `IT_DATASOURCE_*` against Flyway-migrated Postgres: Surefire 575 tests, Failsafe 60 tests, 2 skipped. BUILD SUCCESS.

## References

Issue #99. Issue #72 decisions L3, L4, L13, and the 20/12 login route. `specs/99-login-token-contract/plan.md`.
