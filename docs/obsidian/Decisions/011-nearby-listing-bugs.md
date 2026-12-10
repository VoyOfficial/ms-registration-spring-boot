---
type: decision
date: 2026-12-10
status: accepted
tags: [decision, place, api]
---

# 011 - Nearby listing bugs (issue 66)

## Pagination field

`NearbyPlacesResponse` serializes the existing token as `nextPageToken` and as `nextTokenPage`. Both values are identical. `nextPageToken` matches the query parameter and `mapNearbyPlacesResponse.ts` on `voy-app-react-native` `develop`. `nextTokenPage` stays so clients that already read it keep working. The token text, cursor, and HMAC are unchanged. Issue #68 owns that redesign.

Null tokens stay omitted (`NON_NULL`), same as before.

## isSaved

`CurrentUserPort` returns null. The Bearer credential is the shared API access token from [[Decisions/010-api-access-token-filter]], not a user principal. There is no user id to look up, and a client-supplied id would be spoofable. Recommendations already copy `Place.isSaved` when a user id exists. Until login exists, `isSaved` stays false. Nearby and search still pass `false` into `PlaceResponse.fromDomain`.

## Default recommendations

V21 set `end_recommendation` to the migration date plus one year and is not edited. V22 extends only those 11 `google_place_id` values, and only when `end_recommendation` is still exactly `start_recommendation` plus one year, to today plus 10 years. A null end, a shorter campaign, and a longer custom window are not rewritten. It does not change `status` and does not touch other sponsors.

Eligibility stays the existing rule: `status`, a start date that is not in the future, and an end date that is today or later. There is no second catalog of seed ids in the service. Hide a place with `status = false` or with an end date that has passed.

## Related

- [[ISSUE-66]]
- [[Modules/place]]
- [[Decisions/010-api-access-token-filter]]
- [[Decisions/002-issaved-and-distance-not-on-place]]
