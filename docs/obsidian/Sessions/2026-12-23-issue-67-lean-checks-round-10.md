---
type: session
date: 2026-12-23
workitems: [ISSUE-67]
tags: [session, place, nearby, v2, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-67]]
parent_session: [[2026-12-23-issue-67-lean-checks-round-9]]
---

# Session: Issue 67 — lean-checks round 10

## Objetivo

Rodar `/speckit.lean-checks` na V2 depois do round 10 e alinhar plano, checks, tasks e provas com status fechado desconhecido, reabertura so com status explicito e fallback que fecha linha existente.

## Completado

- [x] Criteria 8 e 9 passam a citar status ausente, enriquecimento/revalidacao/upsert e hit fechado que casa com linha existente
- [x] `tasks.md` ganha a fase do round 10
- [x] Place e PlaceDetails mapeiam status ausente como nulo; OPERATIONAL reabre; CLOSED_PERMANENTLY fecha
- [x] Fallback fecha linha existente pelo mesmo casamento do upsert, inclusive nome e coordenada da base propria
- [x] Hit fechado novo continua sem persistir
- [x] `./mvnw clean verify` verde com `IT_DATASOURCE_*`

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `plan.md` / `checks.md` / `tasks.md` | Round 10 no Criteria, Coverage e tasks |
| `PlacePersistService` / `GoogleFallbackService` | Casamento do upsert no hit fechado |
| `PlaceNearbyMappingTest` / `PlaceDetailsMappingTest` | Status ausente, OPERATIONAL e CLOSED_PERMANENTLY |
| `NearbyV2FallbackHttpPostgresTest` | Fecha linha OSM pelo nome e coordenada |

## Proximo passo

`/speckit.verify` numa sessao independente. Sem pull request.
