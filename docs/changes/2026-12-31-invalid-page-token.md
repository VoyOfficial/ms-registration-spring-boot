# Invalid pagination token on recommendations and search

**Date**: 2026-12-31
**Type**: HTTP contract
**Files Changed**: `GetRecommendedPlacesService.java`, `SearchPlacesService.java`, `PlaceController.java`

## Problem

`GET /v1/places/recommendations` and `POST /v1/places/search` accepted a present invalid `nextPageToken` and returned 200 with the first page. Nearby already returns 400 for the same input. `GetRecommendedPlacesService.decodeOffset` and `SearchPlacesService.decodePagination` caught `IllegalArgumentException` from `PaginationTokenEncoder.decode` and fell back to offset 0.

## Solution

Both services treat a null, empty, or blank token as the first page. Any other token that the encoder rejects becomes `InvalidPaginationTokenException`. `InvalidPaginationTokenAdvice` already maps that exception to 400.

```java
if (nextPageToken == null || nextPageToken.isBlank()) {
    return 0;
}
try {
    return PaginationTokenEncoder.decode(nextPageToken).getOffset();
} catch (IllegalArgumentException e) {
    throw new InvalidPaginationTokenException("malformed");
}
```

## Impact

Recommendations and search now return 400 with `The pagination token is invalid or expired. Start again without nextPageToken.` when `nextPageToken` is present and invalid. Omitted, empty, and blank tokens still start at the first page. A valid HMAC token still paginates. Nearby stays 400. Discover stays 422. No schema change.

## Validation

`./mvnw clean verify` with `IT_DATASOURCE_*`: Surefire 581 tests, Failsafe 66 tests, 2 skipped. BUILD SUCCESS. `RUN_PLACES_LIVE_IT=true ./scripts/run-places-live-it.sh`: PlacesApiClientIT 4 tests, BUILD SUCCESS.

## References

Issue #86. Decisions A–F in `specs/86-invalid-page-token/plan.md`.
