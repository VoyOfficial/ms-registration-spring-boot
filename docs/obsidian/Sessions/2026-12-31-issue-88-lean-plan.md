---
type: session
date: 2026-12-31
workitems: [ISSUE-88]
tags: [session, bugfix, auth, lean-plan]
status: in-progress
parent_workitem: [[ISSUE-88]]
parent_session: none
---

# Session: Issue 88 — lean-plan autenticar antes de validar o corpo

## Objetivo

Rodar `/speckit.lean-plan` para a #88 em `fix/88-auth-before-validation` a partir de `develop` @ `6fcf079`. Só o plano e os checks. Sem código de produção, sem `/speckit.tasks`, sem `/speckit.implement`, sem pull request.

## Completado

- [x] Issue #88 lida (QA 31/12/2026, produção Render, `develop` @ `6fcf079`). Sem comentários. Sem parent.
- [x] Contexto de auth: decisões da #72 (L3/L4/L6/L9/L13), #73 (A–G) e #75 (senha forte). Work Item `ISSUE-88` e sessão anterior desta issue não existiam.
- [x] `specs/88-auth-before-validation/plan.md` com Problem, Flow, Impact, Relations, Surface, Landing, Criteria e decisões A–H adotadas
- [x] `specs/88-auth-before-validation/checks.md` com C1–C14 para `/speckit.verify`
- [x] Commit `c9f5956` (plano e checks) e `8619c5e` (sessão Obsidian); push de `fix/88-auth-before-validation`

## Decisões técnicas

- A: filtro servlet novo depois do JWT, 401 antes do `DispatcherServlet`
- B: gate em todas as rotas que já lançam `UnauthenticatedException`, inclusive GET da lista e dedup resolve
- C: qualquer request sem `userId` autenticado (header ausente ou JWT inválido)
- D: só autenticação antes do `@Valid`; 403 de papel fica no serviço
- E: mesmo `StandardError` e chave `error.auth.unauthenticated` do 401 atual
- F: manter `UnauthenticatedException` nos serviços
- G: não editar `ExceptionHandlerAdvice` (overlap com a #89)
- H: nenhuma migration; V1–V46 intactas

## Arquivos modificados

| Arquivo | Mudança |
| --- | --- |
| `specs/88-auth-before-validation/plan.md` | Plano lean da #88 |
| `specs/88-auth-before-validation/checks.md` | Checks C1–C14 |
| `docs/obsidian/Sessions/2026-12-31-issue-88-lean-plan.md` | Sessão deste plano |
| `docs/obsidian/Work Items/Bugs/ISSUE-88.md` | Work Item novo |
| `docs/obsidian/CURRENT_WORK.md` | #88 entra em Active |

## Relacionado

- [[ISSUE-72]]
- [[ISSUE-73]]
- [[ISSUE-75]]
- [[2026-12-17-issue-72-login-auth]]
- [[2026-12-24-issue-73-login-rate-limit-lean-plan]]

## Próximos passos

- [ ] Revisão humana de `specs/88-auth-before-validation/plan.md`
- [ ] Implementação numa sessão nova, depois `/speckit.verify` numa sessão que não escreveu o código
- [ ] Sem pull request nesta etapa
