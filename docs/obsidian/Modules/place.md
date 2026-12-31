---
type: module
date: 2026-10-12
status: in-progress
tags: [module, place]
---

# Place

Nearby: database first (filter by `google_types`), Google fallback, HMAC pagination tokens bound to a rounded location plus radius and type, with a stable distance+id cursor, page size 20 ([[ISSUE-68]]). Invalid, expired, or search-mismatched nearby tokens return 400. `PAGINATION_SECRET_KEY` is required and has no built-in default. Search (issue #54): hybrid DB first + Google Text Search ([[Decisions/008-search-places-hybrid-source]]); Filter labels PT map 1:1 to primary `google_types` (`restaurant`, `cafe`, `lodging`, `night_club`, `park`, `gym`, `tourist_attraction`); response reuses `NearbyPlacesResponse` / `PlaceResponse` ([[Decisions/009-search-reuses-place-response]]); `latitude`/`longitude` required; HTTP **POST** `/v1/places/search` with query `place` (not path); empty → **204**, end-of-pagination empty page → **200** with no next-page field; default ordination `Mais próximo`; name matches farther than 5 km from the given coordinates are dropped before ordination, including Google Text Search hits (Google `radius` is a bias); shape `SearchPlacesUseCase` + `SearchPlacesService` (+ Text Search on `GooglePlacesPort`). List responses (`GET /v1/places`, recommendations, and search) return the next-page token as `nextPageToken` and the same value as the deprecated alias `nextTokenPage` ([[ISSUE-66]], [[Decisions/011-nearby-listing-bugs]]). Nearby tokens are the bound cursor from [[ISSUE-68]]. Search and recommendations still use the older offset token. Recommendations: bounding box + haversine + ranking; active = `status` and an open date window; `range` or the 10 km default is a hard haversine cap. A null `end_recommendation` is not a recommendation. Flyway `V22` extends a V21 Gramado/Canela row only when its end date is still exactly the start date plus one year, to today plus 10 years. Other windows stay as stored. `V21` still bootstraps them for remote/mobile validation ([[ISSUE-50]], [[ISSUE-66]]).

`isSaved` is per-user (`user_saved_places`), not a column used by JPA on `place`. Recommendations copy that flag onto the response. `CurrentUserHelper` returns null: `Authorization: Bearer` is a shared API access token, not a user session ([[Decisions/010-api-access-token-filter]]), so `isSaved` stays false until login exists. Nearby and search still map `isSaved` as false in the controller. List distance is computed at read time.

List payloads (`GET /v1/places`, recommendations, name search) set `PlaceResponse.photo` to the principal image as raw base64, with no API key and no data-uri prefix. The list omits the `photos` gallery and keeps only a photo of at most 400px and 150KB. Nearby and text search download that one photo with a timeout. The full gallery stays on place details. `POST /v1/places/search` binds `{ types, ordination }` from the JSON body. Live Google checks: `PlacesApiClientIT` (`RUN_PLACES_LIVE_IT=true`) and `RenderPlacesSmokeIT` against local (`RUN_PLACES_SMOKE_IT=true PLACES_SMOKE_BASE_URL=http://localhost:8080`) or Render (`RUN_RENDER_IT=true`). Helper: `./scripts/run-places-live-it.sh [--with-smoke]`.

Sponsored registry (`POST /v1/places`): resolves eligibility from `registration.sponsor` by normalized name and city (`approved` and `subscription_active`), enriches via Google Places (`getPlaceFromText`), rejects duplicates by `googlePlaceId`, persists recommendation window (`status=true`, start/end). Missing, unapproved, or inactive sponsors get 403. Spreadsheet import: `scripts/import-sponsors.py`.

## Related

- [[ISSUE-68]]
- [[ISSUE-66]]
- [[ISSUE-59]]
- [[Decisions/011-nearby-listing-bugs]]
- [[ISSUE-27]]
- [[ISSUE-43]]
- [[PR-38]]
- [[ISSUE-89]]
- [[2026-10-12-issue-27-sponsored-place-registry]]
- [[2026-10-19-issue-43-sponsor-eligibility-table]]
- [[2026-08-29-refactor-place-query-services]]
- [[2026-08-29-place-query-review-fixes]]
- [[Decisions/001-recommended-places-stay-in-domain]]
- [[Decisions/002-issaved-and-distance-not-on-place]]
- [[Decisions/003-keep-issaved-column-until-all-nodes-upgraded]]
- [[Decisions/004-merge-into-create-get-place-from-db]]
- [[Decisions/005-sponsorship-eligibility-on-registry-request]]
- [[Decisions/006-sponsor-table-eligibility]]
- [[Decisions/008-search-places-hybrid-source]]
- [[Decisions/009-search-reuses-place-response]]
