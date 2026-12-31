---
type: session
date: 2026-12-31
workitems: [ISSUE-98]
tags: [session, bugfix, place, photos, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-98]]
parent_session: [[2026-12-31-issue-98-missing-photos-lean-plan]]
---

# Session: Issue 98 — lean-checks do plano de fotos ausentes

## Objetivo

Rodar `/speckit.lean-checks` numa sessão nova sobre `fix/98-missing-photos` em `dfb2c83`. Conferir `plan.md` e `checks.md` contra a issue #98, o código em `develop` @ `6fcf079` e a irmã #92 (`fix/92-search-photo-refetch`). Sem código de produção, sem pull request.

## Completado

- [x] Issue #98, plano e checks lidos; recomendações, discover, persistência, Details, quota e seed V21 conferidos
- [x] Plano da #92 lido; attach da busca, V42 e timeout sem banner não entram nesta branch
- [x] Gaps reais fechados em `specs/98-missing-photos/plan.md` e `checks.md`
- [x] C1–C14 continuam um check por critério
- [x] Nenhum arquivo em `src/` alterado

## Gaps fechados no plano

- Details 404 lança `PlaceDetailsNotFoundApiClientException`; o advice devolve 404 e derrubaria a lista por causa de `ChIJSpaceAdvCanelaTest01`
- `OverQueryLimitApiClientException` vira 429 se o fill não capturar
- Default `pageSize=5` nas recomendações; C1 com 11 itens exige `pageSize` ≥ 11; página 2 não pode buscar foto da página 1
- `findPlaceByGooglePlaceId` não hidrata banner como `toListWithPrincipalPhoto`; heal precisa `findAllPlacePhotoById` e pular V42
- Mock de Details monta `Photo` sem `photo_reference` e carimbaria falso negativo
- Photo permanente sem bytes precisa do mesmo `photo_checked_at`; timeout continua sem carimbo, como a #92 na busca
- Photo de último recurso da #67 não pode passar a consumir quota extra
- V47 também está no plano da #81 e da #96; migration desta issue é V47+ renumerável
- C4, C7, C8 e C9 não cobriam discover, destino ausente nem 404 da lista

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `specs/98-missing-photos/plan.md` | Problem, Flow, Impact, Landing, Criteria e decisões C/E/G/J |
| `specs/98-missing-photos/checks.md` | Provas C1–C14 alinhadas ao código, à paginação e à #92 |
| `docs/obsidian/Sessions/2026-12-31-issue-98-missing-photos-lean-checks.md` | Sessão desta conferência |
| `docs/obsidian/Work Items/Bugs/ISSUE-98.md` | Link da sessão nova |
| `docs/obsidian/CURRENT_WORK.md` | Próximo passo da #98 |

## Relacionado

- [[ISSUE-67]]
- Issue GitHub #92 (`fix/92-search-photo-refetch`)
- Issue GitHub #96
- [[Modules/place]]
- [[2026-12-31-issue-98-missing-photos-lean-plan]]

## Próximo passo

Implementar o Landing numa sessão nova. `/speckit.verify` numa sessão que não implementou o código. Sem pull request.
