---
type: session
date: 2026-12-31
workitems: [ISSUE-82]
tags: [session, place, nearby, ranking, lean-plan]
status: in-progress
parent_workitem: [[ISSUE-82]]
parent_session: none
---

# Session: Issue 82 — lean-plan ranking local-first no nearby

## Objetivo

Rodar `/speckit.lean-plan` para a #82 em `fix/82-nearby-ranking` a partir de `develop` @`6fcf079`. Só o plano. Sem código de produção, sem `/speckit.tasks`, sem `/speckit.implement`, sem pull request.

## Completado

- [x] Issue #82 lida (sem comentários). QA 31/12/2026 contra produção. Parent #67. Contexto #72/#73/#75 já em `develop`.
- [x] Work Item `ISSUE-82` não existia; sessão anterior desta issue não existia.
- [x] Causa conferida no código: `GetNearbyPlacesService` ordena por distância; `normalizePlace` descarta campos V2; `voy.places.v2.nearby-enabled` não é lido por nenhuma classe Java.
- [x] `specs/82-nearby-ranking/plan.md` e `checks.md` (C1–C13). Decisões D1–D7 adotadas.
- [x] Sobreposição registrada: #80 (fórmula local-first) e #81 (base própria / jobs) ficam fora.

## Decisões adotadas

- D1: ranking no serviço V1; não rotear para discover; não trocar o app
- D2: default `voy.places.v2.nearby-enabled=true`; env como kill switch
- D3: `normalizePlace` preserva campos V2
- D4: cursor/versão novos; token antigo com ranking ligado → 400
- D5: não editar LocalScore, exclusões, discover, jobs
- D6: sem migration
- D7: não mudar o `ORDER BY` SQL compartilhado

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `specs/82-nearby-ranking/plan.md` | Plano lean da #82 |
| `specs/82-nearby-ranking/checks.md` | Checks C1–C13 para `/speckit.verify` |
| `docs/obsidian/Sessions/2026-12-31-issue-82-nearby-ranking-lean-plan.md` | Sessão deste plano |
| `docs/obsidian/Work Items/Bugs/ISSUE-82.md` | Work Item novo |

## Próximo passo

Revisão humana do plano. Implementação numa janela nova. Sem pull request.
