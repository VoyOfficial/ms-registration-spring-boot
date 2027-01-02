---
type: session
date: 2026-12-31
workitems: [ISSUE-86]
tags: [session, bug, place, pagination, implement]
status: in-progress
parent_workitem: [[ISSUE-86]]
parent_session: [[2026-12-31-issue-86-invalid-page-token-lean-checks]]
---

# Session: Issue 86 — implementação do token de paginação inválido

## Objetivo

Rodar `/speckit.tasks` e `/speckit.implement` em `fix/86-invalid-page-token` a partir do plano e dos checks após lean-checks independente (`737df4c`). Sem pull request. Sem `/speckit.verify`.

## Links

- **Work Item**: [[ISSUE-86]]
- **Sessions Anteriores**: [[2026-12-31-issue-86-invalid-page-token-lean-checks]]
- **Módulos**: [[Modules/place]]
- **Relacionado**: [[ISSUE-68]], [[ISSUE-66]], [[ISSUE-54]]

## Completado

- [x] `decodeOffset` e `decodePagination` tratam `isBlank()` como primeira página e relançam token inválido
- [x] OpenAPI 400 de recomendações e busca cita `error.places.pagination.token.invalid`
- [x] Testes de unidade, advice, OpenAPI e `InvalidPageTokenHttpPostgresIT` contra Postgres/Flyway
- [x] `./mvnw clean verify`: Surefire 581/0/0/0, Failsafe 66/0/0/2
- [x] Gate 2: `PlacesApiClientIT` 4/0/0/0
- [x] Checks C1–C14 marcados. Sem PR. Sem verify nesta sessão.
- [x] `generatePlaceListB` unused removido de `GetRecommendedPlacesServiceTest` para o gate jscpd do push (arquivo caiu para 947 linhas)

## Decisões técnicas

- Reuso de `InvalidPaginationTokenException` e da advice 400 do nearby
- Token em branco (`isBlank()`) continua primeira página
- Sem migration

## Arquivos

| Arquivo | Mudança |
| --- | --- |
| `src/main/java/br/voy/domain/service/GetRecommendedPlacesService.java` | `decodeOffset` recusa token inválido |
| `src/main/java/br/voy/domain/service/SearchPlacesService.java` | `decodePagination` recusa token inválido |
| `src/main/java/br/voy/application/controller/PlaceController.java` | OpenAPI 400 |
| `src/test/java/br/voy/domain/service/GetRecommendedPlacesInvalidPageTokenTest.java` | Unidade de recomendações |
| `src/test/java/br/voy/application/controller/InvalidPageTokenHttpPostgresIT.java` | IT Postgres |
| `specs/86-invalid-page-token/tasks.md` | T001–T018 |
| `docs/changes/2026-12-31-invalid-page-token.md` | Contrato HTTP |

## Próximos passos

- [x] PR #104 aberto; sessão seguinte: [[2027-01-02-issue-86-pr-104]]
- [ ] `/speckit.verify` numa sessão que não implementou este código
