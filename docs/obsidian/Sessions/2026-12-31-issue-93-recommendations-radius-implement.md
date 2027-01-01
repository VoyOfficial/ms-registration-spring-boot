---
type: session
date: 2026-12-31
workitems: [ISSUE-93]
tags: [session, bugfix, place, recommendations, implement]
status: in-progress
parent_workitem: [[ISSUE-93]]
parent_session: [[2026-12-31-issue-93-recommendations-radius-lean-checks]]
---

# Session: Issue 93 — implementação do raio duro das recomendações

## Objetivo

Rodar `/speckit.tasks` e `/speckit.implement` em `fix/93-recommendations-radius` a partir do plano e dos checks C1–C14. Sem pull request e sem `/speckit.verify`.

## Completado

- [x] `git pull --ff-only` até `cde3343`
- [x] `specs/93-recommendations-radius/tasks.md` gerado a partir do plano Lean (sem `spec.md`)
- [x] `GetRecommendedPlacesService` lê candidatos uma vez no raio efetivo; haversine usa esse raio; expansão removida
- [x] OpenAPI de `range` descreve teto duro
- [x] ITs Postgres com `NearbyV2PostgresSupport`, seeds V21 e `limitMaxBoundingBox=100`
- [x] `./mvnw clean verify` verde: Surefire 586/0/0/0, Failsafe 60/0/0/2
- [x] Push bloqueado pelo jscpd (13,85%); removido `generatePlaceListB()` não usado; gate em 6,43%
- [x] HEAD `1f7f606` em `origin/fix/93-recommendations-radius`

## Decisões técnicas

- Sem migration. Sem `@Min`/`@DecimalMin`. Sem porta da #90.
- Campo Java `INCREMENTAL_BOUNDING_BOX_RADIUS_KM` removido; yaml/env permanecem.
- `GetRecommendedPlacesServiceTest` sem `@Test` novo; ficou com 945 linhas depois de apagar a lista clone não usada.
- `.dockerignore` chegou a entrar no implement e saiu no fix round 1: fora do Landing e sem uso no Dockerfile.

## Arquivos

| Arquivo | Mudança |
| --- | --- |
| `src/main/java/br/voy/domain/service/GetRecommendedPlacesService.java` | Raio duro, sem expansão |
| `src/main/java/br/voy/application/controller/PlaceController.java` | Texto OpenAPI de `range` |
| `src/test/java/br/voy/domain/service/GetRecommendedPlacesRadiusTest.java` | Unidade do teto |
| `src/test/java/br/voy/application/controller/RecommendedPlacesRadiusHttpPostgresTest.java` | IT Postgres da QA |
| `src/test/java/br/voy/infrastructure/config/openapi/OpenApiDocsSmokeTest.java` | Afirma o texto de `range` |
| `src/test/java/br/voy/domain/service/GetRecommendedPlacesServiceTest.java` | Expansão vira leitura única; `generatePlaceListB` removido |
| `specs/93-recommendations-radius/tasks.md` | T001–T019 |
| `docs/changes/2026-12-31-recommendations-radius.md` | Registro da mudança |

## Relacionado

- [[ISSUE-87]]
- [[ISSUE-90]]
- [[Modules/place]]

## Próximo passo

`/speckit.verify` numa sessão que não implementou este código. Sem pull request.
