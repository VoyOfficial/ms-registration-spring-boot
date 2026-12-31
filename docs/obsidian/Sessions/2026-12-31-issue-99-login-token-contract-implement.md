---
type: session
date: 2026-12-31
workitems: [ISSUE-99]
tags: [session, auth, login, implement]
status: in-progress
parent_workitem: [[ISSUE-99]]
parent_session: [[2026-12-31-issue-99-login-token-contract-lean-checks]]
---

# Session: Issue 99 — implement contrato do token no login

## Objetivo

Rodar `/speckit.tasks` e `/speckit.implement` em `fix/99-login-token-contract` a partir de `b5b1589`. Travar o contrato: login 200 devolve `{ "token" }`; `X-User-Token` permanece cabeçalho de pedido. Sem pull request. Sem `/speckit.verify` nesta sessão.

## Completado

- [x] Branch atualizada com `git pull --ff-only` até `b5b1589`
- [x] `specs/99-login-token-contract/tasks.md` (T001–T021)
- [x] Testes de aceite em Postgres real + Flyway afirmam corpo `token`, ausência de `X-User-Token` na resposta e ausência de JWT em `Authorization`
- [x] Prova autenticada em `POST /v1/curators/places`
- [x] OpenAPI, README e handoff mobile descrevem os dois passos
- [x] `./mvnw clean verify`: Surefire 575, Failsafe 60, 2 skipped, BUILD SUCCESS

## Arquivos modificados

| Arquivo | Mudança |
| --- | --- |
| `specs/99-login-token-contract/tasks.md` | Tasks da implementação |
| `src/test/java/br/voy/application/controller/AuthAcceptance.java` | Contrato 200/401/422 do login |
| `src/test/java/br/voy/application/controller/AuthControllerTest.java` | 200/401/422/429 sem cabeçalho de resposta |
| `src/test/java/br/voy/application/controller/LoginAuthApiTokenIT.java` | 200 com API token sem `X-User-Token` na resposta |
| `src/test/java/br/voy/application/controller/LoginRateLimitIT.java` | 429 sem `token` e sem `X-User-Token` |
| `src/test/java/br/voy/infrastructure/config/openapi/OpenApiDocsSmokeTest.java` | 200 com `LoginResponse.token` |
| `src/main/java/br/voy/application/controller/AuthController.java` | Descrição OpenAPI do 200 |
| `src/main/java/br/voy/application/controller/response/LoginResponse.java` | Descrição do campo `token` |
| `src/main/java/br/voy/infrastructure/config/openapi/OpenApiConfig.java` | Emissão no corpo; uso no pedido |
| `README.md` | Seção Login em dois passos |
| `docs/remote-deploy.md` | Handoff: ler `body.token` |
| `docs/changes/2026-12-31-login-token-contract.md` | Registro da mudança |

## Próximo passo

`/speckit.verify` numa sessão que não implementou este código. Sem pull request.
