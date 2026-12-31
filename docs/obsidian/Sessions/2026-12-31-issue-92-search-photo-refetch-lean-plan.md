---
type: session
date: 2026-12-31
workitems: [ISSUE-92]
tags: [session, place, search, photo, lean-plan]
status: in-progress
parent_workitem: [[ISSUE-92]]
parent_session: none
---

# Session: Issue 92 — lean-plan busca local-first e reuso de foto

## Objetivo

Rodar `/speckit.lean-plan` para a #92 em `fix/92-search-photo-refetch` a partir de `develop` @ `6fcf079`. Só plano e checks. Sem código de produção, sem `/speckit.tasks`, sem `/speckit.implement`, sem pull request.

## Completado

- [x] Issue #92 lida (QA 31/12/2026 contra produção, sem comentários). Parent: [[ISSUE-54]]. Spec aceita: `specs/67-v2-nearby-local-first/` (orçamento de foto da página)
- [x] Work Item `ISSUE-92` não existia; sessão anterior da #92 não existia
- [x] `specs/92-search-photo-refetch/plan.md` com Problem, Flow, Impact, Relations, Surface, Landing, Criteria e decisões D1–D9
- [x] `specs/92-search-photo-refetch/checks.md` com C1–C12
- [x] Commit `d8c4df9` e push de `fix/92-search-photo-refetch`

## Decisões acordadas

- D1: união de match por nome com `google_types` no raio de 5 km quando o termo é categoria (`restaurante` → `restaurant`)
- D2: pular Google quando essa união local enche a página
- D3: `textSearchWithoutPhotos`; foto só da página atual, orçamento 5 s
- D4: `photo` continua base64 cru; URL fica para mudança coordenada com o app
- D5: reusar `place_photos` e `savePlacePhoto`
- D6: attach mínimo em `SearchPlacesService`; não chamar `GoogleFallbackService`
- D7: sem migration; V1–V46 intactas
- D8: diff mínimo; #94 (paginação) e #98 (fotos discover/recommendations) ficam nas próprias branches
- D9: estouro do orçamento devolve o lugar sem banner; a lista não falha

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `specs/92-search-photo-refetch/plan.md` | Plano lean da #92 |
| `specs/92-search-photo-refetch/checks.md` | Checks C1–C12 |
| `docs/obsidian/Sessions/2026-12-31-issue-92-search-photo-refetch-lean-plan.md` | Sessão deste plano |
| `docs/obsidian/Work Items/Tasks/ISSUE-92.md` | Work Item novo |
| `docs/obsidian/CURRENT_WORK.md` | #92 entra em Active |

## Relacionado

- [[ISSUE-54]]
- [[ISSUE-67]]
- [[Modules/place]]
- [[Decisions/008-search-places-hybrid-source]]
- [[Decisions/009-search-reuses-place-response]]
- [[2026-11-09-issue-54-place-search-lean-checks]]
- [[2026-11-14-place-search-hang]]
- [[2026-11-14-list-photo-size-limit]]

## Próximo passo

Revisão humana de `specs/92-search-photo-refetch/plan.md`. Depois, `/speckit.lean-checks` numa sessão nova. Sem pull request.
