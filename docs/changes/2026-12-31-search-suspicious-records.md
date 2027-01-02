# Search rating confidence and duplicate collapse

**Date**: 2026-12-31
**Type**: Bug Fix
**Files Changed**: `SearchPlacesService.java`, `SearchDuplicateCollapser.java`, `SearchRatingConfidence.java`, `SearchPlacesRequest.java`, `application.yaml`

## Problem

`POST /v1/places/search` ranked `Mais avaliados` by raw `rating`, so a 5.0 score with 2 reviews could sit next to a 4.5 score with 1,316 reviews. Search also skipped `HardExclusionPolicy`, and `saveIfAbsent` keyed only on `googlePlaceId`, so two Google rows with the same normalized name a few meters apart both appeared.

## Solution

`Mais avaliados` now ranks a place by rating only when `userRatingsTotal` meets `voy.places.search.min-ratings-for-rank` (default 10). Rankable places come before unranked places; unranked places sort by distance.

`SearchDuplicateCollapser` keeps one published survivor per `PlaceNameNormalizer.matchKey` within `voy.places.search.duplicate-radius-meters` (default 50) of that survivor. The survivor is the highest review count, then rating, then lowest id. Membership is measured against the survivor only, so A-B-C does not chain past the radius.

A Google hit that loses that group is not inserted. A hit that wins the group, or that matches nothing, still goes through `saveIfAbsent`. Search applies `HardExclusionPolicy` before `normalizePlace`. The stored `rating` and `userRatingsTotal` stay in the JSON.

When the database page is short, search collapses the combined eligible set (database plus Google) before filling page slots. Every `googlePlaceId` in a collapsed group is marked shown on the page where the survivor appears, so hit order cannot leave the loser on page 1 and the survivor on page 2.

Paging uses `shownPlaceIds` instead of an offset into a list that can change between pages. When the current page still needs Google, search fetches Google, collapses the combined database and Google set once, and fills only unseen combined survivors. Persisted leftovers come back from the database. Google's next-page token advances only after those unseen survivors are consumed. A shown loser id still blocks that loser, and a group winner that has not been returned yet still appears on the next page. A shown place is also recorded by internal id (`local-{id}`), so a local row without `googlePlaceId` does not repeat and later pages can return new results. Before the name-and-radius collapse, database and Google rows with the same `googlePlaceId` become one candidate and the persisted row keeps its id and photo. A Google hit whose id belongs to an excluded local row stays out. If a combined leftover is still unseen, the token keeps the Google page that produced it. The search calls Google once per request; the next Google page is fetched on the client's following request.

## Impact

Search no longer lets a low-volume rating outrank a confident rating, and it no longer returns two published rows with the same normalized name within 50 m of the survivor. Nearby, discover, recommendations, LocalScore, and Flyway migrations are unchanged. The HTTP query contract stays the same.

## Validation

`./mvnw test -Dtest=SearchRatingConfidenceTest,SearchDuplicateCollapserTest,SearchPlacesServiceTest,SearchSuspiciousRecordsHttpPostgresTest` against Flyway-migrated Postgres, then `./mvnw clean verify` with `IT_DATASOURCE_*`.

## References

Issue #97. Plan: `specs/97-suspicious-records/plan.md`.
