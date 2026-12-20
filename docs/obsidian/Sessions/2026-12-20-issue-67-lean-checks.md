---
type: session
date: 2026-12-20
workitems: [ISSUE-67]
tags: [session, place, nearby, v2, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-67]]
parent_session: [[2026-12-20-issue-67-rebase-login]]
---

# Session: Issue 67 — lean-checks

## Objetivo

Derivar `checks.md` do plano aceito, inclusive a decisão C4 dos jobs, e fechar as provas da #67 contra Postgres com Flyway.

## Completado

- [x] Plano e `checks.md` alinhados ao rebase (V26–V32) e à decisão C4 (`@Scheduled` + `VOY_JOBS_ENABLED`)
- [x] `is_local` só com veredito `LOCAL`
- [x] Persistência V1 do Google grava TTL de 30 dias no schema migrado
- [x] Provas V2 usam `IT_DATASOURCE_*` e o banco `voy_nearby_v2_it`

## Próximo passo

`/speckit.verify` numa sessão que não implementou este código. Sem pull request.

## Arquivos principais

- `specs/67-v2-nearby-local-first/checks.md`
- `src/main/java/br/voy/domain/service/CurationService.java`
- `src/main/java/br/voy/domain/service/PlacePersistService.java`
- `src/test/java/br/voy/infrastructure/repository/relational/NearbyV2MigratedSchemaTest.java`
