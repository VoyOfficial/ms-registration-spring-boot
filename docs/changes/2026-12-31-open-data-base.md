# Open data base and job catch-up

## Problem

Production discover returned only `origin=GOOGLE`. Open-data URIs were empty, jobs had no last-run record, and the free Render instance sleeps through the 03:00–05:30 cron window. Only `gramado-canela` existed as a destination.

## Solution

Empty OSM URI with live enabled queries Overpass per destination bbox, one 0.12° tile at a time, up to `voy.opendata.max-tiles` (default 48). Each tile is persisted immediately. A bbox above the cap keeps the tiles already read and records `open data tile cap exceeded`. A logged-in discover coordinate outside every destination queues an OSM `admin_level=8` municipality with default quota; the request does not wait for Overpass. Unauthenticated discover does not create a destination. `voy.opendata.destination-create-daily-max` (default 20) caps new `osm-*` destinations per day. Catch-up, cron, and admin runs write `registration.job_run`. Health exposes `openData`.

```java
if (destinationProvisionService != null) {
    destinationProvisionService.ensure(
            coordinates.getLatitude(), coordinates.getLongitude());
}
```

## Impact

The own base can fill for any consulted municipality without a destination seed. Dense São Paulo tiles keep the city center. FSQ OS and Cadastur still need a file URI with coordinates. Ranking and nearby stay unchanged. V1–V46 stay unchanged. V47 adds `job_run` and `job_lock`. V48 adds `destination.created_at`.

## Validation

`./mvnw clean verify` with `IT_DATASOURCE_*`.

## References

Issue #81. Plan `specs/81-open-data-base/plan.md`.
