---
type: session
date: 2027-01-01
workitems: [ISSUE-89]
tags: [session, bugfix, dedup, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-89]]
parent_session: [[2026-12-31-issue-89-dedup-422-fix-r1]]
---

# Session: Issue 89 — lean-checks após implementação

## Objetivo

Rodar `/speckit.lean-checks` numa sessão nova sobre `fix/89-dedup-422` em `5ebeda966ce017063a01684bcf966908649d0fb9`. Conferir plano, checks, tasks e código da GitHub #89. Sem pull request.

## Completado

- [x] Criteria 1–11 têm C1–C11; as provas citadas em `checks.md` existem
- [x] Todo Java alterado contra `develop` está no Landing do plano
- [x] `tasks.md` ainda apontava as provas #89 para `NearbyV2AdminHttpPostgresTest`; alinhado a `DedupResolveValidationHttpPostgresTest`
- [x] Landing pedia 404 na URI prefixada sem `.contextPath`; entrou `prefixedUriWithoutContextPathReturns404`
- [x] Removido `insertActiveCurator` sem uso; C3/C4 e C5 ganharam asserts de corpo
- [x] `CuratorPlaceControllerTest` usa `status().isUnprocessableEntity()`; a classe Postgres usa os helpers com `isUnprocessableEntity()` e `isNotFound()`
- [x] jscpd acima de 7% contra `develop` registrado em `checks.md` como duplicação pré-existente de `ExceptionHandlerAdvice`
- [x] Sem migration; V1–V46 intactas

## Gaps

- `tasks.md` e `docs/changes` descreviam a classe Postgres antiga
- Handoff de `checks.md` omitia `NearbyV2AdminHttpPostgresTest`, prova de C4
- URI `/api/registration/...` sem `.contextPath` não tinha método nomeado

## Arquivos

| Arquivo | Mudança |
| --- | --- |
| `PlaceDedupAdminControllerTest.java` | prova 404 sem context-path |
| `DedupResolveValidationHttpPostgresTest.java` | asserts C3/C4 via helper |
| `ValidationErrorAssertions.java` | `expectUnknownDecision` e `expectUnknownCandidate` |
| `CuratorPlaceControllerTest.java` | corpo 422 e `isUnprocessableEntity()` |
| `NearbyV2HttpPostgresFixture.java` | remove helper sem uso |
| `specs/89-dedup-422/plan.md` | Landing, decisão F, próximo passo |
| `specs/89-dedup-422/checks.md` | C2, Handoff, nota jscpd pré-existente |
| `specs/89-dedup-422/tasks.md` | classe e métodos das provas |
| `docs/changes/2026-12-31-dedup-resolve-validation-422.md` | validação aponta a classe dedicada |

## Relacionado

- [[ISSUE-89]]
- [[2026-12-31-issue-89-dedup-422-fix-r1]]
- [[Modules/place]]

## Próximo passo

`/speckit.verify` numa sessão que não implementou este código. Sem pull request.
