---
type: session
date: 2026-12-31
workitems: [ISSUE-80]
tags: [session, bugfix, place, nearby, v2, lean-plan]
status: in-progress
parent_workitem: [[ISSUE-80]]
parent_session: none
---

# Session: Issue 80 — lean-plan regra local-first

## Objetivo

Rodar `/speckit.lean-plan` para a #80 em `fix/80-local-first-ranking` a partir de `develop` @`6fcf079`. Só o plano e os checks. Sem código de produção, sem `/speckit.tasks`, sem `/speckit.implement`, sem pull request.

## Completado

- [x] Issue #80 lida (QA 31/12/2026, produção Render, `develop` @`6fcf079`; sem comentários)
- [x] Contexto: spec `specs/67-v2-nearby-local-first/`, #67 (decisões `7654957975` e 21/12), #72, #73, #75
- [x] Irmãs do mesmo QA conferidas, sobretudo #81, #82, #95 e #97
- [x] Work Item `ISSUE-80` não existia; foi criado. Sessão anterior da #80 não existia
- [x] `specs/80-local-first-ranking/plan.md` e `checks.md` (C1–C14), decisões D1–D9 adotadas
- [x] Commit `e08a08a` e push de `fix/80-local-first-ranking`

## Decisões adotadas

- D1: proveniência OSM/FSQ/Cadastur/curador sobe no ranking; `is_local` continua só curador
- D2: nearby só ganha filtro de visita/cidade; ordem por distância fica na #82
- D3: discover calcula grupo, rede, observação e score no request
- D4: `hidden`/`value` só com proveniência de base própria ou curador
- D5: rede por `is_chain` ou token global de nome; não grava `is_chain`
- D6: atração não local vai para observação mesmo sem hotspot derivado
- D7: `VisitPlacePolicy` no discover e no nearby, mesmo sem `placeType`
- D8: sem migration; V1–V46 intactas
- D9: busca por nome fora desta issue

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `specs/80-local-first-ranking/plan.md` | Plano lean da #80 |
| `specs/80-local-first-ranking/checks.md` | Checks C1–C14 |
| `docs/obsidian/Sessions/2026-12-31-issue-80-local-first-ranking-lean-plan.md` | Sessão deste plano |
| `docs/obsidian/Work Items/Bugs/ISSUE-80.md` | Work Item novo |
| `docs/obsidian/CURRENT_WORK.md` | #80 entra em Active |

## Relacionado

- [[ISSUE-67]]
- [[ISSUE-80]]
- [[Modules/place]]
- [[2026-12-24-issue-67-lean-checks-after-develop-merge]]
- [[2026-12-21-issue-67-owner-decisions]]

## Próximo passo

Implementar o Landing de `specs/80-local-first-ranking/plan.md` numa sessão nova. Depois `/speckit.verify` numa sessão que não escreveu o código. Sem pull request nesta etapa de plano.
