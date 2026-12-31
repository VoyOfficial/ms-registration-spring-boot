# Dedup resolve returns 422 on invalid body

**Date**: 2026-12-31
**Type**: Bugfix
**Files Changed**: `ExceptionHandlerAdvice.java`

## Problem

`POST /api/registration/v1/admin/places/dedup/{id}/resolve` with `{}` returned 400 `Validation Error`. Login, signup, curator create, and curator places already return 422 for the same Bean Validation failure. OpenAPI on the resolve endpoint already declared 422. `DedupDecisionInvalidException` already returned 422. Only `@Valid` on the body fell through to 400 because `usesUnprocessableValidation` did not recognize the dedup path.

## Solution

After stripping `/api/registration` when present, `usesUnprocessableValidation` treats a path that starts with `/v1/admin/places/dedup/` and ends with `/resolve` as 422. The existing exact-path set and the `/v1/curators/places/` prefix stay as they are.

Example: `POST /api/registration/v1/admin/places/dedup/999999999/resolve` with `{}` and no `X-User-Token` now returns 422 with `errors.decision`.

## Impact

Invalid resolve bodies return 422. Valid resolve, 401, 403, 404, 409, and `dedup.decision.invalid` stay the same. Auth still runs after body validation until issue 88. `POST /v1/places` still returns 400 on invalid Bean Validation. No schema change.

## Validation

```bash
IT_DATASOURCE_URL=jdbc:postgresql://localhost:5432/voy_nearby_v2_it \
IT_DATASOURCE_NO_ADMIN_URL=jdbc:postgresql://localhost:5432/voy_login_noadmin \
IT_DATASOURCE_USERNAME=postgres \
IT_DATASOURCE_PASSWORD=password \
./mvnw clean verify
```

Result: BUILD SUCCESS. Surefire 582 tests, 0 failures, 0 errors, 0 skipped. Failsafe 60 tests, 0 failures, 0 errors, 2 skipped. `NearbyV2AdminHttpPostgresTest` covers blank decision, issue reproduction without `X-User-Token`, unknown decision, and missing candidate against Flyway-migrated Postgres.

## References

- Issue 89
- Related: Issue 88
