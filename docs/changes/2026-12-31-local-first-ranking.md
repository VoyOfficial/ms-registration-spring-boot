# Local-first ranking on discover and visit filter on nearby

**Date**: 2026-12-31
**Type**: Bugfix
**Files Changed**: `VisitPlacePolicy.java`, `ChainPlaceDetector.java`, `OwnBaseProvenance.java`, `LocalFirstRanker.java`, `LocalPlaceSignals.java`, `LocalRelevanceComparator.java`, `DiscoverPlacesService.java`, `GetNearbyPlacesService.java`, `GoogleFallbackService.java`, `LocalScoreRecomputeJob.java`

## Problem

Issue 80 found production discover and nearby ordered only by distance. Google-only rows received LocalScore from category, chains such as McDonald's stayed high, and hotels, banks, schools, and the city itself entered the list.

## Solution

Discover now ranks live: curator-local, then own-base provenance, then Google-only, then observation. A chain is `is_chain` or a global name token after `PlaceNameNormalizer` (`McDonald's` becomes `mcdonald s`; `bk` does not match `Bank`). Google-only rows keep persistable `hidden`, `value`, and hotspot at 0. `VisitPlacePolicy` drops non-visit types, untyped default-list rows, and a name equal to `place.city`. Nearby V1 keeps distance order and applies the same visit filter.

Example: an OSM cafe farther away stays ahead of a closer Google cafe even when both `local_score` values are null.

## Impact

Discover order and membership change. Nearby membership drops non-visit and city rows; nearby order stays distance. `is_local` stays curator-only. No migration. Search, recommendations, open-data jobs, and nearby local-first order stay out of this change.

## Validation

```bash
IT_DATASOURCE_URL=jdbc:postgresql://localhost:5432/voy_nearby_v2_it \
IT_DATASOURCE_NO_ADMIN_URL=jdbc:postgresql://localhost:5432/voy_login_noadmin \
IT_DATASOURCE_USERNAME=postgres \
IT_DATASOURCE_PASSWORD=password \
./mvnw clean verify
```

Result after fix round 1 and the lean-checks test merge: BUILD SUCCESS. Surefire 589 tests, 0 failures. Failsafe 60 tests, 0 failures, 2 skipped.

## References

- Issue 80
- Related: Issue 67, Issue 81, Issue 82
