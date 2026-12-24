---
type: session
date: 2026-12-23
workitems: [ISSUE-67]
tags: [session, place, nearby, v2, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-67]]
parent_session: [[2026-12-23-issue-67-lean-checks-round-14-independent]]
---

# Session: Issue 67 — lean-checks round 15 independente

## Objetivo

Rodar `/speckit.lean-checks` numa sessao nova sobre `plan/67-v2-nearby-places` e conferir o matcher por nome normalizado, o conflito do vinculo de curador, o mapeamento Tripadvisor no sobrevivente, o lookup de coordenada ausente, o 409 i18n, a tabela OSM→Google, o hotspot em precisao plena, `voy.opendata.allowed-hosts`, a remocao de `applyGoogleDetails` e as chaves `place.missing`/`destination.missing`.

## Completado

- [x] C1–C16 conferidos contra `plan.md` e as provas de `checks.md`
- [x] Matcher da base propria compara nome normalizado na caixa de 50 m
- [x] Prova HTTP Postgres: vinculo de curador sem sobrevivente publicado responde 409 com i18n
- [x] Prova HTTP Postgres: mapeamento Tripadvisor sem sobrevivente publicado responde 404
- [x] Recalculo persiste o sinal de hotspot em precisao plena
- [x] Lookup de coordenada ausente, hosts permitidos, tabela de tipos e chaves i18n conferidos
- [x] `./mvnw clean verify` com `IT_DATASOURCE_*`: Surefire 536/0/0/0, Failsafe 35/0/0/2

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `NearbyV2AdminHttpPostgresTest` | 409 do vinculo de curador sem sobrevivente publicado |
| `TripadvisorMappingIT` | 404 do mapeamento sem sobrevivente publicado |
| `NearbyV2MigratedSchemaTest` | Hotspot persistido em precisao plena |
| `CuratorPlaceController` | OpenAPI 409 inclui `place.persistence.conflict` |
| `checks.md` / `tasks.md` | Provas independentes do round 15 |

## Proximo passo

`/speckit.verify` numa sessao independente. Sem pull request.
