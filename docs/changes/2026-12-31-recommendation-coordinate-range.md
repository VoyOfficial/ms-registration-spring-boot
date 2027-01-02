# Recommendation coordinate range returns 400

**Date**: 2026-12-31
**Type**: Bugfix
**Files Changed**: `PlaceController.java`, `RecommendedPlacesCoordinateValidator.java`, `InvalidRecommendationCoordinateException.java`, `InvalidRecommendationCoordinateAdvice.java`, `messages.properties`

## Problem

`GET /v1/places/recommendations?latitude=123&longitude=-50.8764` returned 404. The binder accepted 123 as a `Double`, the search ran with a coordinate outside [-90, 90], and the empty result became `RecommendedPlacesNotFoundException`.

## Solution

`PlaceController.getRecommendedPlaces` validates latitude and longitude with `RecommendedPlacesCoordinateValidator` before calling the use case. Out-of-range, `NaN`, and infinite values throw `InvalidRecommendationCoordinateException`. `InvalidRecommendationCoordinateAdvice` maps that to 400 and `DefaultResponse`.

Example: `latitude=123` returns `latitude fora do intervalo [-90, 90]`.

## Impact

Recommendations reject latitude outside [-90, 90] and longitude outside [-180, 180] with 400. Inclusive bounds, `(0, 0)`, non-numeric `formato errado`, missing parameters, API-token 401, Gramado 200, and in-range 404 stay as they were. Nearby, search, and discover are unchanged. No schema change.

## Validation

```bash
IT_DATASOURCE_URL=jdbc:postgresql://localhost:5432/voy_nearby_v2_it \
IT_DATASOURCE_NO_ADMIN_URL=jdbc:postgresql://localhost:5432/voy_login_noadmin \
IT_DATASOURCE_USERNAME=postgres \
IT_DATASOURCE_PASSWORD=password \
./mvnw clean verify
```

## References

- Issue #85
- `specs/85-latitude-validation/plan.md`
