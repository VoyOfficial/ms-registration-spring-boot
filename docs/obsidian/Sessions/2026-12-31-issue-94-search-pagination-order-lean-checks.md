---
type: session
date: 2026-12-31
workitems: [ISSUE-94]
tags: [session, bug, place, search, pagination, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-94]]
parent_session: [[2026-12-31-issue-94-search-pagination-order-lean-plan]]
---

# Session: Issue 94 — lean-checks independente do plano de ordem global

## Objetivo

Rodar `/speckit.lean-checks` numa sessão nova sobre `fix/94-search-pagination-order` em `8e28135`. Conferir o plano contra o código, a issue #94 e os planos irmãos #86 e #92. Sem código de produção, sem pull request.

## Completado

- [x] HEAD local e remoto em `8e28135`; diagnóstico do bug confere com `SearchPlacesService` em `6fcf079`
- [x] Decisão C realinhada à #92: página local cheia não chama Google; o ranking congela o que a primeira página coletou
- [x] Decisão D/E realinhada à #86: token inválido, adulterado, expirado ou snapshot sumido → 400 `error.places.pagination.token.invalid`; `isBlank()` = primeira página
- [x] V47, TTL/cleanup no Render free, retry do token Google e teto de 3 páginas Text Search fechados no plano
- [x] `checks.md` rederivado para C1–C16
- [x] Nenhum arquivo em `src/` alterado

## Gaps fechados no plano

- C forçava Google mesmo com 20 hits locais e contradizia a #92
- D/E mantinham o fallback de primeira página; a #86 e o token com snapshot pedem 400
- C4/C9/C10 e os testes `mustSkipGoogleWhenDbFillsPage` / `mustTreatInvalidTokenAsFirstPage` estavam invertidos em relação ao overlap
- Coletar 3 páginas com o `textSearch` atual (foto por hit) estourava latência no free; a coleta do ranking fica sem foto e só ocorre se a página local não encher
- Migration presa em V47 sem regra de renumerar no merge; cleanup sem teto/purge explícitos e sem recusar job agendado
- `findPlacesByIds` não preserva ordem; OpenAPI 400 e Gate 2 Places faltavam no Landing

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `specs/94-search-pagination-order/plan.md` | Overlap #86/#92, latência, V47, TTL |
| `specs/94-search-pagination-order/checks.md` | C1–C16 |
| `docs/obsidian/Sessions/2026-12-31-issue-94-search-pagination-order-lean-checks.md` | Sessão desta conferência |
| `docs/obsidian/Work Items/Bugs/ISSUE-94.md` | Link da sessão nova |
| `docs/obsidian/CURRENT_WORK.md` | Próximo passo da #94 |

## Próximo passo

Implementar o Landing numa sessão nova. Sem pull request.
