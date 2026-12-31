---
type: session
date: 2026-12-31
workitems: [ISSUE-81]
tags: [session, bugfix, place, opendata, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-81]]
parent_session: [[2026-12-31-issue-81-open-data-base-lean-plan]]
---

# Session: Issue 81 — lean-checks do plano da base própria vazia

## Objetivo

Rodar `/speckit.lean-checks` numa sessão nova sobre `fix/81-open-data-base` em `0747ab2`. Conferir `specs/81-open-data-base/plan.md` e `checks.md` contra a issue #81, o código em `6fcf079` e os gates do repo. Corrigir lacunas reais só nos artefatos de plano. Sem código de produção, sem pull request.

## Completado

- [x] Issue #81 lida; plano e checks existiam
- [x] Código conferido: URI vazia → `created 0`; `syncAll` usa `readAll()`; `save` de destino não grava quota; jobs só `@Scheduled`; README sem `VOY_OPENDATA_*`; `render.yaml` sem jobs/opendata
- [x] Dump oficial Cadastur: CSV sem lat/lon; trimestre atual em XLSX; URL default do plano anterior responde 404
- [x] Plano e checks atualizados (decisões A revisada, L–O novas, C1–C14)
- [x] Sem alteração em `src/`

## Gaps fechados no plano

- Cadastur live no dump oficial não coloca ponto: falta coordenada; URL inventada 404
- Live OSM precisava de `readWithin` por bbox; `readAll()` nacional estoura o free plan
- `JobPipelineService` em domain não pode injetar `*Job` (`ArchitectureFitnessTest`)
- Hibernação no meio da corrida deixaria `RUNNING`/409 eternos sem `locked_until`
- Catch-up default true quebraria `JobsSchedulingEnabledTest` sem yaml de teste
- `save` de cobertura não pode apagar quota
- C3/C6/C7/C8 tinham prova incompleta (cron, GET por `runId`, log de subida, URI FSQ/Cadastur off)

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `specs/81-open-data-base/plan.md` | Lacunas fechadas; decisões A–O |
| `specs/81-open-data-base/checks.md` | C1–C14 alinhados ao Criteria novo |
| `docs/obsidian/Sessions/2026-12-31-issue-81-open-data-base-lean-checks.md` | Sessão desta conferência |
| `docs/obsidian/Work Items/Bugs/ISSUE-81.md` | Link da sessão nova |
| `docs/obsidian/CURRENT_WORK.md` | #81 aponta para estes lean-checks |

## Relacionado

- [[ISSUE-67]]
- [[ISSUE-80]]
- [[ISSUE-82]]
- [[Modules/place]]
- [[2026-12-31-issue-81-open-data-base-lean-plan]]

## Próximo passo

Implementação numa sessão que não escreveu o plano nem estes checks. Depois `/speckit.verify`. Sem pull request.
