---
type: session
date: 2026-12-31
workitems: [ISSUE-99]
tags: [session, auth, login, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-99]]
parent_session: [[2026-12-31-issue-99-login-token-contract-lean-plan]]
---

# Session: Issue 99 — lean-checks do contrato do token no login

## Objetivo

Rodar `/speckit.lean-checks` numa sessão nova sobre `fix/99-login-token-contract` em `ec7a465513057d0ca1556808a674d91893395975`. Conferir `plan.md` e `checks.md` contra a issue #99, o código atual, a #72/#73 e as irmãs #83/#88. Sem código de produção, sem pull request.

## Completado

- [x] Plano conferido: login 200 continua `{ "token" }`; `X-User-Token` permanece cabeçalho de pedido; o `AxiosAdapter` do app só lê `body`
- [x] Gaps reais fechados no plano e nos checks
- [x] Nenhum arquivo em `src/` alterado

## Gaps fechados

- C3 e o Landing usavam `GET /v1/users/{id}`, rota pública, como prova de autenticação
- C2/C4/C5/C6 apontavam testes que hoje passam sem afirmar ausência de `X-User-Token` na resposta, ausência de JWT em `Authorization`, corpo sem `token` em 401/422/429 e schema OpenAPI do 200
- Criteria 10 proibia qualquer arquivo da #88, mas `AuthAcceptance` / `AuthFlowBase` são compartilhados; README e `docs/remote-deploy.md` também são da #83
- Flow dizia que o filtro JWT responde 401; o filtro só deixa de autenticar

## Arquivos

| Arquivo | Mudança |
| --- | --- |
| `specs/99-login-token-contract/plan.md` | Prova autenticada, overlap e Flow do filtro |
| `specs/99-login-token-contract/checks.md` | C1–C10 com provas que falham se o contrato sumir |
| `docs/obsidian/Sessions/2026-12-31-issue-99-login-token-contract-lean-checks.md` | Sessão desta conferência |
| `docs/obsidian/Work Items/Tasks/ISSUE-99.md` | Link da sessão nova |
| `docs/obsidian/CURRENT_WORK.md` | Próximo passo da #99 |

## Próximo passo

Implementar o Landing numa sessão nova. `/speckit.verify` numa sessão que não implementou o código. Sem pull request.
