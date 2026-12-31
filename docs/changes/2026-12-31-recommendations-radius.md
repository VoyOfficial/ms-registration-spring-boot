# Recommendations stay inside the requested radius

**Date**: 2026-12-31
**Type**: Bug Fix
**Files Changed**: `GetRecommendedPlacesService.java`, `PlaceController.java`, `GetRecommendedPlacesRadiusTest.java`, `RecommendedPlacesRadiusHttpPostgresTest.java`

## Problem

`GET /v1/places/recommendations?latitude=-30.0410&longitude=-51.2229&range=50` returned the 11 Gramado/Canela sponsored seeds, 79–84 km from Porto Alegre. `GetRecommendedPlacesService.findActiveRecommendedPlaces` treated `range` as a starting radius and grew it by 5 km until `LIMIT_MAX_BOUNDING_BOX`. Production sets that ceiling to 100 km, so the expanded haversine filter accepted Gramado. The bounding box is a square, and the haversine used the expanded radius.

## Solution

The service reads candidates once at the effective radius (`range`, or 10 km when omitted). `scorePlace` keeps the existing haversine cut, now against that same radius. Expansion is gone. `LIMIT_MAX_BOUNDING_BOX` still rejects a `range` above the ceiling.

### Rationale

Issue #93 asks for recommendations inside the requested range. Stopping expansion also keeps the default 10 km from reaching Gramado from Porto Alegre.

## Impact

Porto Alegre with `range=50` or with the default radius returns 404 when no sponsored place sits inside that cap. Gramado/Canela with the default 10 km still returns the local V21/V22 seeds. Empty first page stays 404. No migration. Sibling issues #85, #86, #87 and #90 are unchanged on this branch.

## Validation

`./mvnw clean verify` with `IT_DATASOURCE_*`. Proofs: `GetRecommendedPlacesRadiusTest`, `RecommendedPlacesRadiusHttpPostgresTest`.

## References

Issue #93. Spec `specs/93-recommendations-radius/`.
