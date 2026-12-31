---
type: session
date: 2026-12-31
workitems: [ISSUE-84]
tags: [session, bugfix, place, details, lean-plan]
status: in-progress
parent_workitem: [[ISSUE-84]]
parent_session: none
---

# Session: Issue 84 — lean-plan detalhes de lugar local-first

## Objetivo

Rodar `/speckit.lean-plan` para a #84 em `fix/84-place-details` a partir de `develop` @6fcf079. Só o plano. Sem código de produção, sem `/speckit.implement`, sem pull request.

## Completado

- [x] Issue #84 lida (QA 31/12/2026, produção Render, `develop` @6fcf079). Sem comentários na issue
- [x] Contexto: spec `specs/67-v2-nearby-local-first/`, issues fechadas #67, #72, #73, #75 e comentários de decisão
- [x] Work Item `ISSUE-84` não existia; sessão anterior da #84 não existia; parent nenhum
- [x] `specs/84-place-details/plan.md` e `specs/84-place-details/checks.md`
- [x] Decisões A–J adotadas no plano

## Decisões adotadas

- A: base local primeiro; Google só no miss
- B: dígitos → id interno; senão `google_place_id`; senão vínculo `GOOGLE`
- C: hit local não chama o Google
- D: inexistente → 404 `place.missing`, inclusive id numérico
- E: `PENDING_REVIEW` e fusão sem sobrevivente → 404; fechado ainda abre
- F: detalhe devolve só foto e campos já gravados; horário vazio
- G: registro de teste abre enquanto existir; remoção fica na #96
- H: fallback Google não persiste
- I: sem migration
- J: `id` aditivo em `PlaceDetailsResponse`

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `specs/84-place-details/plan.md` | Plano lean da #84 |
| `specs/84-place-details/checks.md` | Checks C1–C14 para `/speckit.verify` |
| `docs/obsidian/Sessions/2026-12-31-issue-84-place-details-lean-plan.md` | Sessão deste plano |
| `docs/obsidian/Work Items/Bugs/ISSUE-84.md` | Work Item novo |
| `docs/obsidian/CURRENT_WORK.md` | #84 entra em Active |

## Relacionado

- [[ISSUE-67]]
- [[ISSUE-72]]
- [[Modules/place]]

## Próximo passo

Implementação numa sessão nova com `/speckit.lean-checks`. Sem pull request neste passo.
