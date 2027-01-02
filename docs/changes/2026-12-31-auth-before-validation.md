# Authenticate before validating protected request bodies

**Date**: 2026-12-31
**Type**: Security
**Files Changed**: `RequireUserAuthenticationFilter.java`, `JwtUserAuthenticationConfig.java`

## Problem

`JwtUserAuthenticationFilter` only fills the security context when `X-User-Token` is a valid JWT. It never rejects a missing or invalid token. Bean Validation on `@RequestBody` then ran first, so `POST /v1/admin/curators`, `POST /v1/curators/places`, and `PUT /v1/curators/places/{id}/tripadvisor-mapping` returned 422 for `{}` without login. The same order made unauthenticated dedup resolve return 400. A valid body without login already returned 401 from the use case.

## Solution

`RequireUserAuthenticationFilter` runs after the JWT filter (`HIGHEST_PRECEDENCE + 40`). It matches the application path, including percent-encoded paths, against the routes that already require a user. If `CurrentUserPort.getCurrentUserId()` is null, it writes 401 `Missing or invalid user token` and stops. Role checks stay in the services after validation.

```java
if (currentUserPort.getCurrentUserId() == null) {
    writeUnauthorized(request, response);
    return;
}
```

Public login, signup, and place reads stay outside the gate. `ExceptionHandlerAdvice` is unchanged.

## Impact

Unauthenticated calls to the protected routes return 401 even when the body is invalid. Authenticated invalid bodies keep the current validation status (422, or 400 on dedup until issue 89). Missing API token still returns the API 401 first when `REQUIRE_API_TOKEN=true`. No schema change.

## Validation

`./mvnw clean verify` with `IT_DATASOURCE_*` against Flyway-migrated Postgres.

## References

Issue 88. Plan: `specs/88-auth-before-validation/plan.md`.
