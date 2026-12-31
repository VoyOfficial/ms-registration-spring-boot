---
type: session
date: 2026-12-31
workitems: [ISSUE-94]
tags: [session, bug, place, search, pagination, lean-plan]
status: in-progress
parent_workitem: [[ISSUE-94]]
parent_session: none
---

# Session: Issue 94 — lean-plan ordem global da paginação da busca

## Objetivo

Rodar `/speckit.lean-plan` para a #94 em `fix/94-search-pagination-order` a partir de `develop` @6fcf079. Só o plano e os checks. Sem código de produção, sem `/speckit.tasks`, sem `/speckit.implement`, sem pull request.

## Links

- **Work Item**: [[ISSUE-94]]
- **Sessions Anteriores**: none
- **Módulos**: [[Modules/place]]
- **Decisões de produto já existentes**: [[Decisions/008-search-places-hybrid-source]], [[Decisions/009-search-reuses-place-response]]
- **Parent de produto**: [[ISSUE-54]]

## Completado

- [x] Issue #94 lida (sem comentários, sem parent GitHub). QA 31/12/2026, produção, `develop` @6fcf079
- [x] Work Item local não existia; sessão anterior desta issue não existia
- [x] Causa confirmada em `SearchPlacesService`: sort só da página atual; Google entra fora da ordem; `offset` no banco depois do persist
- [x] Overlap anotado com #86 e #92
- [x] `specs/94-search-pagination-order/plan.md` e `checks.md`
- [x] Decisões A–J adotadas de forma autônoma

## Decisões adotadas

- A: coletar todas as páginas do Text Search (teto 3), juntar com o banco, ordenar, depois paginar
- B: snapshot Postgres V47, token com chave + offset
- C: primeira página consulta Google mesmo com 20 hits locais
- D: token inválido permanece como hoje; #86 é dona do 400
- E: token amarrado a place, lat/lng, types, ordination
- F: retry do token Google igual ao nearby
- G: desempate distância, id, googlePlaceId
- H: TTL 1800 s, teto 200 snapshots
- I: falha Google no meio da coleta falha o request
- J: snapshot guarda `place.id` após `saveIfAbsent`

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `specs/94-search-pagination-order/plan.md` | Plano lean da #94 |
| `specs/94-search-pagination-order/checks.md` | Checks C1–C14 |
| `docs/obsidian/Work Items/Bugs/ISSUE-94.md` | Work Item novo |
| `docs/obsidian/Sessions/2026-12-31-issue-94-search-pagination-order-lean-plan.md` | Sessão deste plano |
| `docs/obsidian/CURRENT_WORK.md` | #94 entra em Active |

## Relacionado

- [[ISSUE-54]]
- [[ISSUE-68]]
- [[2026-12-10-issue-68-nearby-pagination-token]]

## Próximo passo

Implementação numa sessão seguinte a partir de `specs/94-search-pagination-order/plan.md`. Sem pull request nesta sessão.
