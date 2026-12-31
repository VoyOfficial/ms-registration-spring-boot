# Nearby uses local-first ranking

**Date**: 2026-12-31
**Type**: Bugfix
**Files Changed**: `GetNearbyPlacesService.java`, `NearbyPaginationToken.java`, `PlaceController.java`, `application.yaml`, `README.md`

## Problem

`GET /v1/places` sorted only by distance. `normalizePlace` dropped `origin`, `isLocal`, `inObservation`, `lastResort`, and LocalScore. `voy.places.v2.nearby-enabled` was unused, so production nearby ignored the V2 comparator.

## Solution

When `voy.places.v2.nearby-enabled` is true (production default), nearby sorts with `LocalRelevanceComparator` and paginates with a VERSION 3 cursor of the last snapshot `placeId`/`googlePlaceId`. VERSION 2 tokens return 400 in that mode. The V1 contract stays: 5 km default, page of 20, token 400. `VOY_PLACES_V2_NEARBY_ENABLED=false` restores distance order and VERSION 2.

## Impact

Nearby order follows local relevance when the flag is on. Discover, LocalScore formula, type filters, and jobs are unchanged. No migration.

## Validation

```bash
IT_DATASOURCE_URL=jdbc:postgresql://localhost:5432/voy_nearby_v2_it \
IT_DATASOURCE_NO_ADMIN_URL=jdbc:postgresql://localhost:5432/voy_login_noadmin \
IT_DATASOURCE_USERNAME=postgres \
IT_DATASOURCE_PASSWORD=password \
./mvnw clean verify
```

## References

- Issue 82
- Spec `specs/82-nearby-ranking/plan.md`
