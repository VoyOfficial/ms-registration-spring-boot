---
type: session
date: 2026-12-31
workitems: [ISSUE-84]
tags: [session, bugfix, place, details, fix]
status: in-progress
parent_workitem: [[ISSUE-84]]
parent_session: [[2026-12-31-issue-84-place-details-implement]]
---

# Session: Issue 84 — correções da verify r1

## Objetivo

Corrigir o T008 que ficou marcado sem diff em `PlaceControllerTest`, e os achados da review de `3130222`, em `fix/84-place-details`. Sem pull request e sem `/speckit.verify`.

## Completado

- [x] Três casos de detalhe em `PlaceControllerTest` passam a mockar `PlaceMissingException` e esperar 404 `Place was not found`, via helper compartilhado
- [x] Mapping morto de `PlaceDetailsNotFoundApiClientException` removido do advice
- [x] Seed V21/V22 afirma que cada `googlePlaceId` esperado existe
- [x] HTTP Postgres cobre zero results e invalid request do Google como 404
- [x] Id numérico aceita só ASCII `'0'`–`'9'`
- [x] jscpd vs `origin/develop`: 5.13%
- [x] `./mvnw clean verify` verde: Surefire 599, Failsafe 60 (2 skipped). `PlaceDetailsHttpPostgresTest` rodou no Surefire com 13 testes

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `src/test/java/br/voy/application/controller/PlaceControllerTest.java` | 404 `place.missing` e helpers para o gate de duplicacao |
| `src/main/java/br/voy/application/advice/ExceptionHandlerAdvice.java` | Remove mapping unused de Place Not Found |
| `src/test/java/br/voy/application/controller/PlaceDetailsHttpPostgresTest.java` | Seed obrigatorio e 404 de zero/invalid |
| `src/main/java/br/voy/domain/service/GetPlaceDetailsService.java` | Digitos ASCII no id interno |
| `src/test/java/br/voy/domain/service/GetPlaceDetailsServiceTest.java` | Digitos Unicode nao sao id interno |
| `specs/84-place-details/plan.md` | Path numerico so com ASCII |
| `specs/84-place-details/checks.md` | C2 exige cada seed presente |

## Proximo passo

`/speckit.verify` numa sessao que nao implementou este codigo. Sem pull request.
