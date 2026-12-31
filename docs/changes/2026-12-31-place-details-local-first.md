# Place details read the local database first

**Date**: 2026-12-31
**Type**: Bugfix
**Files Changed**: `GetPlaceDetailsService.java`, `PlaceDetails.java`, `PlaceDetailsResponse.java`, `PlaceController.java`

## Problem

Issue 84: `GET /v1/places/{placeId}` always called Google Places. Recommended Gramado ids that Google no longer recognizes returned 404, and the internal id `3` returned 422.

## Solution

`GetPlaceDetailsService` looks up an ASCII digit-only path as the internal id, otherwise `google_place_id`, otherwise the `GOOGLE` source link. A published local row, including a closed place or coordinates `(0,0)`, is mapped with `PlaceDetails.fromLocal` and stored gallery photos. Google is called only when a non-numeric path misses the database. Not found, zero results, and invalid request from that fallback become `PlaceMissingException`. The fallback does not persist.

Example: `GET /v1/places/ChIJSpaceAdvCanelaTest01` returns 200 from `registration.place` even when `GooglePlacesPort.getPlaceDetails` would throw not found.

## Impact

Recommended places open from the local database. A missing internal id returns 404 `place.missing`. Nearby, discover, search, and recommendations keep their current contracts. No migration. Issue 96 still owns removal of the test seed. Issue 98 still owns missing list photos.

## Validation

```bash
IT_DATASOURCE_URL=jdbc:postgresql://localhost:5432/voy_nearby_v2_it \
IT_DATASOURCE_NO_ADMIN_URL=jdbc:postgresql://localhost:5432/voy_login_noadmin \
IT_DATASOURCE_USERNAME=postgres \
IT_DATASOURCE_PASSWORD=password \
./mvnw clean verify
```

Result: BUILD SUCCESS. Surefire 596 tests, 0 failures. Failsafe 60 tests, 0 failures, 2 skipped.

## References

- Issue 84
- Related: Issue 67, Issue 96, Issue 98
