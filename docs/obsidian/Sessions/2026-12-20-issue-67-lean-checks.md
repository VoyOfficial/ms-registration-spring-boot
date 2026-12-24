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

- [x] Plano e `checks.md` alinhados a V26–V34 e à decisão C4 (`@Scheduled` + `VOY_JOBS_ENABLED`)
- [x] `voy.places.local-score` e `voy.places.recommendations.seed` passam a ligar no YAML
- [x] Seed V2.1 não repete um patrocinado que já está na lista
- [x] `PENDING_REVIEW` oculto nas três listas HTTP no schema migrado
- [x] Provas V2 usam `IT_DATASOURCE_*` e o banco `voy_nearby_v2_it`

## Próximo passo

`/speckit.verify` numa sessão que não implementou este código. Sem pull request.

## Arquivos principais

- `specs/67-v2-nearby-local-first/checks.md`
- `src/main/resources/application.yaml`
- `src/main/java/br/voy/domain/service/RecommendationSeedPolicy.java`
- `src/test/java/br/voy/application/controller/NearbyV2HttpPostgresTest.java`
- `src/test/java/br/voy/application/controller/NearbyV2SeedHttpPostgresTest.java`
