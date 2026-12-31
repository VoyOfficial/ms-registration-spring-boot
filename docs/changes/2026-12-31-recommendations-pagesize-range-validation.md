# Recommendations reject pageSize below 1 and negative range

**Date**: 2026-12-31
**Type**: Bugfix
**Files Changed**: `PlaceController.java`, `ExceptionHandlerAdvice.java`, `messages.properties`

## Problem

Issue 87: `GET /v1/places/recommendations` accepted `pageSize=0`, `pageSize=-5`, and `range=-1` with HTTP 200 and silently used the default page size or radius.

## Solution

`PlaceController` is `@Validated`. `pageSize` uses `@Min(value = 1, message = "{error.places.recommendation.page.size.invalid}")`. `range` uses `@DecimalMin(value = "0", message = "{error.places.recommendation.range.invalid}")`. `ExceptionHandlerAdvice` maps `javax.validation.ConstraintViolationException` to HTTP 400 `DefaultResponse` with the resolved message.

Example: `GET /v1/places/recommendations?latitude=-29.37855&longitude=-50.8744&pageSize=0` returns 400 and `o tamanho da página deve ser no mínimo 1`.

## Impact

Invalid `pageSize` and negative `range` no longer fall back to defaults. Omitted `pageSize`/`range`, `pageSize=1`, and `range=0` stay accepted. Existing 400 responses for `pageSize` above the maximum and `range` above 50 km stay the same. `GetRecommendedPlacesService` is unchanged. No schema change.

## Validation

```bash
IT_DATASOURCE_URL=jdbc:postgresql://localhost:5432/voy_nearby_v2_it \
IT_DATASOURCE_NO_ADMIN_URL=jdbc:postgresql://localhost:5432/voy_login_noadmin \
IT_DATASOURCE_USERNAME=postgres \
IT_DATASOURCE_PASSWORD=password \
./mvnw clean verify
```

Result on `fix/87-pagesize-range-validation`: BUILD SUCCESS. Surefire 589 tests, 0 failures, 0 errors, 0 skipped. Failsafe 60 tests, 0 failures, 0 errors, 2 skipped. `RecommendedPlacesQueryValidationHttpPostgresTest` ran 14 tests against Flyway-migrated Postgres.

## References

- Issue 87
- Related: Issue 85, Issue 86, Issue 90, Issue 93
