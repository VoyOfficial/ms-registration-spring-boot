---
type: session
date: 2026-12-31
workitems: [ISSUE-85]
tags: [session, bug, recommendations, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-85]]
parent_session: [[2026-12-31-issue-85-latitude-validation-lean-plan]]
---

# Session: Issue 85 — lean-checks do plano de faixa de latitude

## Objetivo

Rodar `/speckit.lean-checks` numa sessão nova sobre `fix/85-latitude-validation` em `553b45e`. Conferir o plano contra a issue #85, o código e o HTTP atual. Sem código de produção, sem pull request.

## Completado

- [x] Issue #85 lida (sem comentários). Branch HEAD `553b45e`, igual ao remoto
- [x] HTTP atual: `latitude=123` → 404; `abc` → 400 `formato errado`; `NaN`/`Infinity` → 404
- [x] Plano e checks corrigidos: mensagem de formato, Gramado 200, slice do discover, token 401, OpenAPI, NaN/infinito nos dois eixos
- [x] Nenhum arquivo em `src/` alterado

## Gaps fechados no plano

- Flow dizia que o 400 de formato era `latitude e/ou longitude no formato errado`; o HTTP atual devolve `formato errado`
- C6 aceitava 200 ou 404 em Gramado; no Postgres Flyway o seed V21+V22 devolve 200
- Validador como bean Spring quebraria `DiscoverPlacesWebSlice` / `DiscoverPlacesControllerTest`
- C5 pedia 401 sem IT com `require-api-token=true`
- Landing/C4 não cobriam `Infinity`/`-Infinity` nem longitude `NaN`
- OpenAPI precisava manter os tokens já exigidos pelo smoke

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `specs/85-latitude-validation/plan.md` | Gaps do lean-checks independente |
| `specs/85-latitude-validation/checks.md` | C1–C10 alinhados ao Criteria corrigido |
| `docs/obsidian/Sessions/2026-12-31-issue-85-latitude-validation-lean-checks.md` | Sessão desta conferência |
| `docs/obsidian/Work Items/Bugs/ISSUE-85.md` | Link da sessão nova |
| `docs/obsidian/CURRENT_WORK.md` | Próximo passo da #85 |

## Relacionado

- [[ISSUE-66]]
- [[Modules/place]]

## Próximo passo

Implementar o Landing numa sessão nova. Sem pull request nesta sessão.
