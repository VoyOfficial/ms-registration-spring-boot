---
type: session
date: 2026-12-21
workitems: [ISSUE-67]
tags: [session, place, nearby, v2, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-67]]
parent_session: [[2026-12-21-issue-67-owner-decisions]]
---

# Session: Issue 67 — lean-checks on native PBF and Parquet

## Objetivo

Rodar `/speckit.lean-checks` na implementação da V2 e fechar a decisão `7912609407`: adapters na borda convertem OSM PBF e FSQ OS Parquet.

## Completado

- [x] C1–C16 reexecutados; o único furo era rejeitar PBF/Parquet
- [x] `OsmExtractAdapter` lê PBF; `FsqOsPlacesAdapter` lê Parquet
- [x] `NativeOpenDataIngestPostgresTest` no schema Flyway `voy_nearby_v2_it`
- [x] `./mvnw clean verify` — Surefire 409, Failsafe 33 (2 skipped), BUILD SUCCESS

## Arquivos

| Arquivo | Mudança |
| --- | --- |
| `OsmExtractAdapter` / `OsmPbfConverter` | PBF vira o contrato simplificado |
| `FsqOsPlacesAdapter` / `FsqOsParquetConverter` | Parquet vira o contrato simplificado |
| `NativeOpenDataAdapterTest` / `NativeOpenDataIngestPostgresTest` | Prova PBF e Parquet |

## Próximo passo

`/speckit.verify` numa sessão independente. Sem pull request.
