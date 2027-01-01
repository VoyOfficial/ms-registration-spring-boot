# Fill missing list photos on recommendations and discover

**Date**: 2026-12-31
**Type**: Bug Fix
**Files Changed**: `ListPhotoFillService`, `GetRecommendedPlacesService`, `DiscoverPlacesService`, `GoogleFallbackService`, `PlacePersistService`, `GooglePlacesAdapter`, `GooglePlacesAdapterMock`, `PlacesApiClient`, `ListPhotoFetchException`, `Place`, `PlaceDetails`, `PlaceModel`, `V47__place_photo_checked_at.sql`, `AuthAcceptance`

## Problem

QA on 2026-12-31 against production found 11/11 recommendation cards and 11/60 discover cards without `photo`. The V21 seed stores those sponsored places with an empty `principal_photo` and no `place_photos` row. Recommendations only read the database. `saveIfAbsent` skipped existing seed rows, so nearby/search downloads never landed. Discover only fetched photos for last-resort rows on the current page.

## Solution

After pagination, `ListPhotoFillService` fills the current page of recommendations and discover. A stored banner is reused. A blank reference uses Place Details without downloading the gallery, then `fetchListPhoto`. Failures stay on the list as 200. Timeout and IO on Photo leave `photo_checked_at` empty so the next GET retries. Only a confirmed miss (Details without a reference, or Photo with no bytes) stamps `photo_checked_at`. `GoogleFallbackService.attachPhotos` uses the same fill and pool. `saveIfAbsent` stores incoming list photos on an existing row that still has no banner.

## Impact

Recommendations and discover can return `photo` for seed and local rows that have a Google id or photo reference. Search, place details, and last-resort photo quota stay unchanged. V47 adds `photo_checked_at`. V1–V46 are untouched.

## Validation

`./mvnw clean verify` with `IT_DATASOURCE_*`. Surefire 613, Failsafe 60, 2 skipped live Google. Postgres proofs: `MissingListPhotosHttpPostgresTest`, `MissingListPhotosDiscoverHttpPostgresTest`, `PlacePersistServicePhotoHealPostgresTest`, `V47PhotoCheckedAtMigrationTest`.

## References

Issue #98. Spec `specs/98-missing-photos/`. Page-photo budget from issue #67.
