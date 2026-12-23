---
type: session
date: 2026-12-23
workitems: [ISSUE-67]
tags: [session, place, nearby, v2, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-67]]
parent_session: [[2026-12-23-issue-67-lean-checks-round-15-independent]]
---

# Session: Issue 67 — lean-checks round 16 independente

## Objetivo

Rodar `/speckit.lean-checks` numa sessao nova sobre `plan/67-v2-nearby-places` e conferir o teto de snapshot da pagina 1, o corte de nome e endereco no fallback, a dobra de nome nao latino, os hotspots do destino na curadoria, o allowlist de redirect, o contrato V1 com a flag ligada, `findOwnBaseCandidates` sem nome, o 404 de lugar/destino ausente, o parse unico do Cadastur e o nearby SQL que rejeita so `(0,0)`.

## Completado

- [x] C1–C16 conferidos contra `plan.md` e as provas de `checks.md`
- [x] Cadastur agendado le o extract uma vez para todos os destinos
- [x] Destino ausente na ingestao lanca `DestinationMissingException`
- [x] Provas Postgres para corte de nome/endereco, dobra nao latina, 404 i18n, snapshot sem vaga e nearby `(0,0)`
- [x] `./mvnw clean verify` com `IT_DATASOURCE_*`: Surefire 552/0/0/0, Failsafe 35/0/0/2

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `CadasturSyncJob` | Parse unico por execucao agendada |
| `OpenDataIngestionService` | `syncAll(PlaceSource)` e `DestinationMissingException` |
| `NearbyV2Round16HttpPostgresTest` | Corte de nome e endereco no fallback |
| `NearbyV2Round16PostgresTest` | Candidatos sem filtro de nome e dobra nao latina |
| `NearbyV2MissingHttpPostgresTest` | 404 de `place.missing` e `destination.missing` |
| `DiscoverSnapshotCapHttpPostgresTest` | Pagina 1 no teto devolve `nextPageToken` apos eviccao |
| `DiscoverSnapshotDisabledHttpPostgresTest` | Pagina 1 sem vaga volta 200 sem token |
| `checks.md` / `tasks.md` | Provas do round 16 |

## Proximo passo

`/speckit.verify` numa sessao independente. Sem pull request.
