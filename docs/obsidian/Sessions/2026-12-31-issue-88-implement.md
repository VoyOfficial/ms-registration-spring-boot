---
type: session
date: 2026-12-31
workitems: [ISSUE-88]
tags: [session, bugfix, auth, implement]
status: in-progress
parent_workitem: [[ISSUE-88]]
parent_session: [[2026-12-31-issue-88-lean-checks]]
---

# Session: Issue 88 — tasks e implementacao do gate 401

## Objetivo

Rodar `/speckit.tasks` e `/speckit.implement` em `fix/88-auth-before-validation` a partir de `93b1c49`. Sem pull request e sem `/speckit.verify`.

## Completado

- [x] `git pull --ff-only` ate `93b1c499198bdb4a968f9acd813f5dafa90dbbb5`
- [x] `specs/88-auth-before-validation/tasks.md` gerado a partir do plano lean (sem `spec.md`)
- [x] `RequireUserAuthenticationFilter` registrado em `HIGHEST_PRECEDENCE + 40`
- [x] `AuthBeforeValidationIT` no Postgres migrado, com `REQUIRE_API_TOKEN=true`
- [x] `./mvnw clean verify`: Surefire 584/0/0/0, Failsafe 71/0/0/2
- [x] `ExceptionHandlerAdvice` e migrations intactos

## Arquivos modificados

| Arquivo | Mudanca |
| --- | --- |
| `src/main/java/br/voy/infrastructure/config/security/RequireUserAuthenticationFilter.java` | Gate 401 antes da validacao |
| `src/main/java/br/voy/infrastructure/config/security/JwtUserAuthenticationConfig.java` | Registro do filtro |
| `src/test/java/br/voy/application/controller/AuthBeforeValidationIT.java` | IT C1–C5 e C7–C11 |
| `src/test/java/br/voy/infrastructure/config/security/RequireUserAuthenticationFilterTest.java` | Matcher de path |
| `src/test/java/br/voy/application/controller/AuthAcceptance.java` | 401 sem login nas rotas protegidas |
| `src/test/java/br/voy/application/controller/AuthFlowBase.java` | Teste compartilhado LoginAuthIT / LoginAuthApiTokenIT |
| `src/test/java/br/voy/application/controller/AdminCuratorControllerTest.java` | JWT nos fluxos 201/403/422 |
| `src/test/java/br/voy/application/controller/CuratorPlaceControllerTest.java` | JWT nos fluxos 201/403/409/200 |
| `src/test/java/br/voy/application/controller/PlaceDedupAdminControllerTest.java` | JWT nos fluxos 200/403 |
| `docs/changes/2026-12-31-auth-before-validation.md` | Registro da mudanca |
| `specs/88-auth-before-validation/tasks.md` | Tasks da implementacao |

## Relacionado

- [[ISSUE-72]]
- [[2026-12-31-issue-88-lean-plan]]
- [[2026-12-31-issue-88-lean-checks]]

## Proximos passos

- [ ] `/speckit.verify` numa sessao que nao escreveu este codigo
- [ ] Sem pull request neste passo
