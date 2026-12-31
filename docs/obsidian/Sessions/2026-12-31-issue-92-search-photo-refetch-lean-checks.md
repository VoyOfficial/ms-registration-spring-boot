---
type: session
date: 2026-12-31
workitems: [ISSUE-92]
tags: [session, place, search, photo, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-92]]
parent_session: [[2026-12-31-issue-92-search-photo-refetch-lean-plan]]
---

# Session: Issue 92 — lean-checks do plano de busca e foto

## Objetivo

Rodar `/speckit.lean-checks` numa sessão nova sobre `fix/92-search-photo-refetch` em `f914dc5`, plano `d8c4df9`. Conferir `plan.md` e `checks.md` contra a issue #92, o código atual e as irmãs #86/#91/#94/#97/#98. Sem código de produção, sem pull request.

## Completado

- [x] Issue #92, plano e checks lidos; código de busca, persistência, foto e testes atuais conferido
- [x] Gaps reais fechados em `specs/92-search-photo-refetch/plan.md` e `checks.md`
- [x] C1–C12 continuam um check por critério
- [x] Nenhum arquivo em `src/` alterado

## Gaps fechados no plano

- União nearby disparada também pelo body `types`; `Pizza` + `Restaurantes` mudaria o filtro atual
- `bar` ia para `night_club` e `museu` para `tourist_attraction`; o tipo Google da query é `bar` e `museum`
- União local sem dedup por `googlePlaceId`
- `saveIfAbsent` é void e `findPlaceByGooglePlaceId` não carrega foto; attach precisa recarregar `findPlacesByGooglePlaceIds` para ter `id`
- `savePlacePhoto` é insert cru; V42 unique `(place_id, photo_reference)` exige pular referência já gravada
- Flow falava em download atrasado; D6 pede attach mínimo, sem executor novo
- Adapter precisava manter `textSearchQuery`; nearby/fallback usa outro client
- Mock Mockito de `GooglePlacesPort` não executa default; testes atuais stubam `textSearch`
- `SearchPlacesRadiusIntegrationTest` e `PlaceSearchControllerTest` são H2 / UseCase mockado e não fecham C1, C2, C4, C5
- C4, C5 e C7 não tinham prova que falhasse se hidratação, orçamento, hit fora da página ou unique V42 sumissem

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `specs/92-search-photo-refetch/plan.md` | Flow, Landing, Criteria, D1 e D9 fechados |
| `specs/92-search-photo-refetch/checks.md` | Provas C1–C12 alinhadas ao código e ao Postgres |
| `docs/obsidian/Sessions/2026-12-31-issue-92-search-photo-refetch-lean-checks.md` | Sessão desta conferência |
| `docs/obsidian/Work Items/Tasks/ISSUE-92.md` | Link da sessão nova |
| `docs/obsidian/CURRENT_WORK.md` | Próximo passo da #92 |

## Relacionado

- [[ISSUE-54]]
- [[ISSUE-67]]
- [[Modules/place]]
- [[Decisions/008-search-places-hybrid-source]]
- [[Decisions/009-search-reuses-place-response]]
- [[2026-12-31-issue-92-search-photo-refetch-lean-plan]]

## Próximo passo

Implementar o Landing numa sessão nova. Sem pull request.
