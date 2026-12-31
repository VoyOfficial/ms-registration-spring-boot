---
type: session
date: 2026-12-31
workitems: [ISSUE-83]
tags: [session, bug, auth, login, admin, lean-plan]
status: in-progress
parent_workitem: [[ISSUE-83]]
parent_session: none
---

# Session: Issue 83 — lean-plan reset da senha do admin

## Objetivo

Rodar `/speckit.lean-plan` para a #83 em `fix/83-admin-login` a partir de `develop` @`6fcf079`. Só o plano e os checks. Sem código de produção, sem `/speckit.tasks`, sem `/speckit.implement`, sem pull request.

## Completado

- [x] Issue #83 lida (QA 31/12/2026, produção Render, `develop` @`6fcf079`; sem comentários). Contexto: #72 (bootstrap só cria o admin), #73 (lockout), #75 (política no bootstrap), #99 (contrato do token, overlap)
- [x] Work Item `ISSUE-83` e sessão anterior desta issue: não existiam
- [x] `specs/83-admin-login/plan.md` com Problem, Flow, Impact, Relations, Surface, Landing, Criteria e decisões A–J adotadas
- [x] `specs/83-admin-login/checks.md` com C1–C14 para `/speckit.verify`
- [x] Commit `d8864d4` e push de `fix/83-admin-login`

## Decisões adotadas

- A: reset só com `ADMIN_PASSWORD_RESET=true` na subida; default `false`; sem endpoint HTTP
- B: alvo é o único usuário com papel ADMIN
- C: troca de `ADMIN_EMAIL` só com a flag ligada
- D: reset aplica `PasswordPolicy` da #75; senha fraca não regrava o hash
- E: reset bem-sucedido zera só o lockout de email do admin; IP permanece
- F: nenhuma migration; V1–V46 intactas
- G: contrato 200 do login fica com a #99; esta branch não mexe em `AuthController`
- H: JWT já emitido expira no TTL de 1 h; sem revogação
- I: reset idempotente se email e senha já conferem; desligar a flag depois do login 200
- J: `render.yaml` declara as env de admin/JWT/reset com `sync: false`, sem valor

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `specs/83-admin-login/plan.md` | Plano lean da #83 |
| `specs/83-admin-login/checks.md` | C1–C14 |
| `docs/obsidian/Sessions/2026-12-31-issue-83-admin-login-lean-plan.md` | Sessão deste plano |
| `docs/obsidian/Work Items/Bugs/ISSUE-83.md` | Work Item novo |
| `docs/obsidian/CURRENT_WORK.md` | #83 entra em Active |

## Relacionado

- [[ISSUE-72]]
- [[ISSUE-73]]
- [[ISSUE-75]]
- [[2026-12-17-issue-72-login-auth]]
- [[2026-12-24-issue-73-login-rate-limit-lean-plan]]

## Próximo passo

Revisão humana de `specs/83-admin-login/plan.md`. Implementação numa sessão nova (`/speckit.lean-checks` / código). Sem pull request.
