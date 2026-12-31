# Search reuses the local catalog and stored list photos

**Date**: 2026-12-31
**Type**: Bug Fix
**Files Changed**: `SearchPlacesService.java`, `PlaceSearchFilterMapper.java`, `GooglePlacesPort.java`, `GooglePlacesAdapter.java`, `GooglePlacesAdapterMock.java`, `application.yaml`

## Problem

`POST /v1/places/search?place=restaurante` almost never matched stored names, so every request called Google Text Search and downloaded about 20 list photos. Repeat searches in São Paulo returned about 1.26 MB of base64 after several seconds.

### Root Cause

Local search only used `findPlacesByNameContaining`. `GooglePlacesAdapter.textSearch` downloaded a photo for every hit through `mapResults`. `saveIfAbsent` skipped existing rows, so the extra download was discarded.

## Solution

A category query such as `restaurante` unions name hits with nearby `restaurant` rows inside 5 km. A full local page skips Google. An incomplete page calls `textSearchWithoutPhotos`, reloads stored rows with `findPlacesByGooglePlaceIds`, and downloads a list photo only for current-page rows that still lack a banner, within `voy.places.search.photo-budget-ms`.

### Rationale

The body `types` filter stays a filter. `photo` stays raw base64 for the current app. Pagination and invalid-token handling stay as they are.

## Impact

Repeat category searches can answer from Postgres without Text Search or photo download. First-page Google hits still persist. Discover, recommendations, nearby V1, and schema are unchanged.

## Validation

`SearchPhotoRefetchHttpPostgresTest` against Flyway-migrated Postgres. `./mvnw clean verify` with `IT_DATASOURCE_*`: Surefire 589/0/0/0, Failsafe 60/0/0/2.

## References

- Issue #92
- `specs/92-search-photo-refetch/plan.md`
