# Search pagination keeps a global order

**Date**: 2026-12-31
**Type**: Bug
**Files Changed**: `SearchPlacesService.java`, `SearchPaginationToken.java`, `JdbcSearchSnapshotAdapter.java`, `V47__search_snapshot.sql`, `PlaceController.java`

## Problem

`POST /v1/places/search` sorted only the current page. Page 1 of `"restaurante"` in Gramado ended at 2.08 km and page 2 started at 0.05 km because Google Text Search is not distance-ordered and page 2 appended a new Google batch.

## Solution

The first page collects the local name matches. If that local page is short, it walks Text Search without list photos, up to three Google pages. The combined set is sorted once. When the ranking is longer than one page, ordered place ids are stored in `registration.search_snapshot` and the continuation token carries the snapshot key. Later pages slice that snapshot and do not call Google.

A full local page still skips Google. A present invalid, expired, or mismatched token returns 400 `error.places.pagination.token.invalid`. A blank token is the first page.

## Impact

Search pages follow one ranking for `Mais próximo`, `Mais avaliados`, and `Mais comentados` over the set collected on page 1. Nearby, discover, and recommendations are unchanged. Category union and photo caching stay with issue #92. Recommendation invalid-token handling stays with issue #86.

## Validation

`./mvnw clean verify` with `IT_DATASOURCE_*` and `SearchPlacesPaginationIT` against Flyway-migrated Postgres.

## References

- Issue #94
- `specs/94-search-pagination-order/plan.md`
