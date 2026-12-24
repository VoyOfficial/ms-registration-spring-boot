---
type: session
date: 2026-12-24
workitems: [ISSUE-73]
tags: [session, auth, login, rate-limit, lean-plan]
status: in-progress
parent_workitem: [[ISSUE-73]]
parent_session: none
---

# Session: Issue 73 — lean-plan limite de tentativas de login

## Objetivo

Rodar `/speckit.lean-plan` para a #73 em `plan/73-login-rate-limit` a partir de `develop`. Só o plano. Sem código de produção, sem `/speckit.lean-checks`, sem pull request.

## Completado

- [x] Issue #73 lida (sem comentários). Contexto: #72 (login, 401 genérico, JWT 1 h em `X-User-Token`) e #75 (senha forte, fora deste plano)
- [x] `specs/73-login-rate-limit/plan.md` com Problem, Flow, Impact, Relations, Surface, Landing, Criteria e decisões A–G
- [x] Commit `a3fab33` e push de `plan/73-login-rate-limit`
- [x] Work Item `ISSUE-73` criado; não havia sessão anterior desta issue

## Decisões propostas (aguardam revisão humana)

- A: 5 falhas/email, 20/IP, janela 15 min, lockout 15 min, tudo em propriedade
- B: contadores no Postgres (`V46+`), não em memória nem em cache externo
- C: login com teto email+IP; signup com teto só por IP; rotas autenticadas de fora
- D: no Render, `CF-Connecting-IP` quando presente; senão `getRemoteAddr()`; nunca o leftmost de `X-Forwarded-For`
- E: login bem-sucedido zera só o email
- F: bloqueio checado antes do bcrypt
- G: upsert atômico no Postgres

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `specs/73-login-rate-limit/plan.md` | Plano lean da #73 |
| `docs/obsidian/Sessions/2026-12-24-issue-73-login-rate-limit-lean-plan.md` | Sessão deste plano |
| `docs/obsidian/Work Items/Tasks/ISSUE-73.md` | Work Item novo |
| `docs/obsidian/CURRENT_WORK.md` | #73 entra em Active |

## Relacionado

- [[ISSUE-72]]
- [[2026-12-17-issue-72-login-auth]]

## Próximo passo

Revisão humana de `specs/73-login-rate-limit/plan.md`, sobretudo A–G. Depois, `/speckit.lean-checks` numa sessão nova. Sem pull request.
