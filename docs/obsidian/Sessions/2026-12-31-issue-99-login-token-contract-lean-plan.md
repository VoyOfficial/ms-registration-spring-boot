---
type: session
date: 2026-12-31
workitems: [ISSUE-99]
tags: [session, auth, login, lean-plan]
status: in-progress
parent_workitem: [[ISSUE-99]]
parent_session: none
---

# Session: Issue 99 — lean-plan contrato do token no login

## Objetivo

Rodar `/speckit.lean-plan` para a #99 em `fix/99-login-token-contract` a partir de `develop` @`6fcf079`. Só o plano e os checks. Sem código de produção, sem `/speckit.implement`, sem pull request.

## Work Item

- Primary: [[ISSUE-99]]

## Contexto

- QA de 31/12/2026 contra produção: login devolve o JWT no corpo `token`; não há cabeçalho de resposta `X-User-Token`.
- A #72 (L3/L4/L13 e decisão da rota em 20/12) manda devolver o JWT no login e enviá-lo depois no cabeçalho de pedido `X-User-Token`.
- Work Item `ISSUE-99` não existia. Sessão anterior da #99 não existia. Parent: [[ISSUE-72]].

## Completado

- [x] Issues #99, #72 (comentários de decisão) e #83 lidas; README/OpenAPI e `AuthController` conferidos
- [x] App `voy-app-react-native` (`develop`): `AxiosAdapter` só entrega `body`; login por senha ainda não está ligado
- [x] `specs/99-login-token-contract/plan.md` e `checks.md` (C1–C10)
- [x] Decisões A–D adotadas de forma autônoma
- [x] Commit `5916417` e push de `fix/99-login-token-contract`

## Decisões técnicas

- A: login 200 devolve `{ "token" }`; `X-User-Token` continua cabeçalho de pedido
- B: implementação alinha docs, OpenAPI e testes; HTTP de produção permanece
- C: não alterar o repositório do app nesta issue
- D: não tocar `AdminBootstrap` (#83) nem a ordem 401/422 (#88)

## Arquivos modificados

| Arquivo | Mudança |
| --- | --- |
| `specs/99-login-token-contract/plan.md` | Plano lean da #99 |
| `specs/99-login-token-contract/checks.md` | Checks C1–C10 para `/speckit.verify` |
| `docs/obsidian/Sessions/2026-12-31-issue-99-login-token-contract-lean-plan.md` | Sessão deste plano |
| `docs/obsidian/Work Items/Tasks/ISSUE-99.md` | Work Item novo |
| `docs/obsidian/CURRENT_WORK.md` | #99 entra em Active |

## Relacionado

- [[ISSUE-72]]
- [[ISSUE-73]]
- [[2026-12-17-issue-72-login-auth]]
- [[2026-12-20-issue-72-lean-checks]]

## Próximos passos

- Implementar o Landing numa sessão que não escreveu este plano
- `/speckit.verify` numa sessão que não implementou o código
- Sem pull request neste passo
