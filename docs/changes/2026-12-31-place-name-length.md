# Place Google text length

**Date**: 2026-12-31
**Type**: Bugfix
**Files Changed**: `V47__widen_place_google_text.sql`, `PlaceRowDefaults.java`, `PlacePersistService.java`, `PlaceRegistryService.java`, `OwnBasePlaceMatcher.java`, `PlaceModel.java`

## Problem

`POST /v1/places/search` failed to persist Google hits whose name exceeded `registration.place.name varchar(50)`. Nearby `saveIfAbsent` had the same insert path. Fallback avoided the 500 by clipping names to 50 and addresses to 100.

## Solution

Flyway V47 widens `name`, `address`, `city` and `contact` to `varchar(255)` and `google_types` to `TEXT`. Persist paths clip only above 255. Own-base matching still accepts an OSM name that is exactly the historical raw `substring(0, 50)` of a longer Google name.

```sql
ALTER TABLE registration.place ALTER COLUMN name TYPE varchar(255);
ALTER TABLE registration.place ALTER COLUMN google_types TYPE TEXT;
```

## Impact

Search, nearby, fallback and sponsored registry store Google text up to the new caps. `POST /v1/curators/places` still rejects names longer than 50. `about`, `state`, `document`, `category` and `google_place_id` stay unchanged.

## Validation

`PlaceGoogleTextLengthIT` on Flyway-migrated Postgres. `./mvnw clean verify` with `IT_DATASOURCE_*`.

## References

Issue #91. Decisions A–G in `specs/91-place-name-length/plan.md`.
