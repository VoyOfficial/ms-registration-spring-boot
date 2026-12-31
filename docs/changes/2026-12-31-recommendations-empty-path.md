# Recommendations empty path no longer expands nine photo-loading boxes

**Date**: 2026-12-31
**Type**: Bugfix
**Files Changed**: `GetRecommendedPlacesService.java`, `PlaceRepository.java`, `PlaceJpaRepository.java`, `RelationalPlaceRepository.java`

## Problem

`GET /v1/places/recommendations` in São Paulo returned 404 `não encontrado` after 1–2.6 s. The 404 is the contract: there is no active sponsor near those coordinates. The delay came from expanding 10 km to 50 km in nine bounding-box reads that loaded every published place and its principal photo, then discarded organic rows.

## Solution

Recommendations now read `findActiveRecommendedPlacesWithinBoundingBox`, which returns only active sponsors and does not load `place_photos`. The service probes the expansion ceiling once. If that probe is empty after hard exclusion and haversine, the 10→50 loop is skipped. Seed off still 404s; seed on still runs `finish`. A non-empty probe keeps the existing expansion loop. Photos are loaded only for the returned page through `findPlacesByIds`.

## Impact

Empty recommendations stay 404 with the same message and stop paying nine photo reads. Gramado seed lists stay 200. Expansion still fills an incomplete sponsored page. The requested `range` is still not a hard expansion cap.

## Validation

```bash
IT_DATASOURCE_URL=jdbc:postgresql://localhost:5432/voy_nearby_v2_it \
IT_DATASOURCE_NO_ADMIN_URL=jdbc:postgresql://localhost:5432/voy_login_noadmin \
IT_DATASOURCE_USERNAME=postgres \
IT_DATASOURCE_PASSWORD=password \
./mvnw clean verify
```

Result: BUILD SUCCESS. Surefire 584 tests, 0 failures, 0 errors, 0 skipped. Failsafe 60 tests, 0 failures, 0 errors, 2 skipped.

## References

- Issue 90
- Related: Issue 67, Issue 93
