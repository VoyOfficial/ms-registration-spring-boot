---
type: session
date: 2026-12-31
workitems: [ISSUE-84]
tags: [session, bugfix, place, details, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-84]]
parent_session: [[2026-12-31-issue-84-place-details-lean-plan]]
---

# Session: Issue 84 — lean-checks do plano de detalhes local-first

## Objetivo

Rodar `/speckit.lean-checks` numa sessão nova sobre `specs/84-place-details/plan.md` e `checks.md` em `fix/84-place-details` @ `799d580`. Só o plano. Sem código de produção, sem pull request.

## Completado

- [x] Issue #84 lida; sem comentários
- [x] Work Item `ISSUE-84` e sessão [[2026-12-31-issue-84-place-details-lean-plan]]
- [x] Plano conferido contra o código em `develop` @6fcf079, seed V21/V22, OpenAPI e irmãs #80–#99
- [x] Gaps reais corrigidos em `plan.md` e `checks.md`
- [x] Failsafe com `-Dit.test=NearbyV2SeedHttpPostgresTest`: `No tests were executed`

## Gaps

- Provas HTTP apontavam Failsafe; `*HttpPostgresTest` roda no Surefire
- Criteria omitia `id` aditivo, fechado/`(0,0)`, fallback sem persistir, 404 local sem Google, vínculo com coluna vazia
- Path numérico ainda podia cair em `findPlaceByGooglePlaceId`
- `PlaceControllerTest` tem 918 linhas; 204/422 do detalhe precisam ser reescritos sem passar de 1000
- IT do seed precisava tolerar a #96 apagar `ChIJSpaceAdvCanelaTest01`

## Arquivos

| Arquivo | Mudança |
| --- | --- |
| `specs/84-place-details/plan.md` | Flow, Landing, Criteria e decisão B alinhados às provas e ao limite de 1000 linhas |
| `specs/84-place-details/checks.md` | C1–C14 com prova Surefire e Postgres |
| `docs/obsidian/Sessions/2026-12-31-issue-84-place-details-lean-checks.md` | Sessão desta conferência |
| `docs/obsidian/Work Items/Bugs/ISSUE-84.md` | Link da sessão |
| `docs/obsidian/CURRENT_WORK.md` | Próximo passo: implementar numa sessão nova |

## Próximo passo

Implementação numa sessão nova com `/speckit.lean-checks`. Sem pull request.
