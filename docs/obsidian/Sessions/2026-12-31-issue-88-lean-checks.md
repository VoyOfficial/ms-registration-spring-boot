---
type: session
date: 2026-12-31
workitems: [ISSUE-88]
tags: [session, bugfix, auth, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-88]]
parent_session: [[2026-12-31-issue-88-lean-plan]]
---

# Session: Issue 88 — lean-checks do plano autenticar antes de validar

## Objetivo

Rodar `/speckit.lean-checks` numa sessão nova sobre `fix/88-auth-before-validation` em `20c910fcec74253942620e0befec08d2e114a3aa`. Conferir o plano contra a issue #88 e o código. Sem código de produção, sem pull request.

## Completado

- [x] Plano e checks lidos em `specs/88-auth-before-validation/`
- [x] Issue #88, filtros, controllers, `ExceptionHandlerAdvice` e testes atuais conferidos
- [x] Gaps reais fechados no plano e em C1–C14
- [x] Nenhum arquivo em `src/` alterado

## Gaps fechados no plano

- Landing de `AuthBeforeValidationIT` não listava C2 completo (sem `exp`, `aud`, malformado, header em branco), C9 nem C10
- C1 não amarrava o perfil `REQUIRE_API_TOKEN=true` nem `LoginAuthIT` / `LoginAuthApiTokenIT`
- Padrões de path, `CurrentUserPort` e path percent-encoded não estavam explícitos
- C6 não citava o 200 do mapping; C14 não rodava os `@SpringBootTest` que já mandam JWT

## Arquivos

| Arquivo | Mudança |
| --- | --- |
| `specs/88-auth-before-validation/plan.md` | Gaps de Landing, Flow, Relations e Criteria |
| `specs/88-auth-before-validation/checks.md` | C1–C14 rederivados |
| `docs/obsidian/Sessions/2026-12-31-issue-88-lean-checks.md` | Sessão desta conferência |
| `docs/obsidian/Work Items/Bugs/ISSUE-88.md` | Link da sessão nova |
| `docs/obsidian/CURRENT_WORK.md` | Próximo passo da #88 |

## Próximo passo

Implementar o Landing numa sessão nova. Depois `/speckit.verify` numa sessão que não escreveu o código. Sem pull request.
