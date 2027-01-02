---
type: session
date: 2026-12-31
workitems: [ISSUE-85]
tags: [session, bug, recommendations, implement]
status: in-progress
parent_workitem: [[ISSUE-85]]
parent_session: [[2026-12-31-issue-85-latitude-validation-lean-checks]]
---

# Session: Issue 85 — implementação da faixa de latitude

## Objetivo

Rodar `/speckit.tasks` e `/speckit.implement` em `fix/85-latitude-validation` a partir de `38ca783`. Sem pull request e sem `/speckit.verify`.

## Completado

- [x] `specs/85-latitude-validation/tasks.md` T001–T018
- [x] Validação no controller: `RecommendedPlacesCoordinateValidator` sem bean Spring
- [x] 400 `DefaultResponse` com as chaves de faixa; `ExceptionHandlerAdvice` intocado
- [x] ITs Postgres Flyway: C1–C6; 401 com `require-api-token=true`
- [x] `./mvnw clean verify` verde: Surefire 582, Failsafe 67 (2 skipped)

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `PlaceController.java` | Valida faixa antes do use case; OpenAPI 400 |
| `RecommendedPlacesCoordinateValidator.java` | Faixa inclusiva, NaN e infinito |
| `InvalidRecommendationCoordinateException.java` | Chaves i18n |
| `InvalidRecommendationCoordinateAdvice.java` | 400 + DefaultResponse |
| `messages.properties` | Duas chaves novas |
| Testes C1–C10 | Unidade, MockMvc, ITs Postgres |
| `docs/changes/2026-12-31-recommendation-coordinate-range.md` | Contrato HTTP |

## Relacionado

- [[ISSUE-85]]
- [[Modules/place]]

## Próximo passo

Continua em [[2027-01-02-issue-85-pr-102-security-review]]: PR #102 aberto; `/speckit.verify` ainda pendente numa sessão que não implementou este código.
