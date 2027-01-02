---
type: session
date: 2026-12-31
workitems: [ISSUE-82]
tags: [session, place, nearby, ranking, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-82]]
parent_session: [[2026-12-31-issue-82-nearby-ranking-lean-plan]]
---

# Session: Issue 82 — lean-checks independente do plano de ranking nearby

## Objetivo

Rodar `/speckit.lean-checks` numa sessão nova sobre `fix/82-nearby-ranking` em `b68eaf6`. Conferir `specs/82-nearby-ranking/plan.md` e `checks.md` contra a issue #82, o código em `develop` @`6fcf079` e os gates do repositório. Sem código de produção, sem pull request.

## Completado

- [x] Causa do plano confirmada: nearby ordena por distância; `normalizePlace` descarta campos V2; nenhuma classe Java lê `voy.places.v2.nearby-enabled`
- [x] Escopo permanece na #82; #80 (fórmula) e #81 (base/jobs) ficam de fora
- [x] Gaps reais fechados no plano e nos checks (C1–C13)
- [x] Nenhum arquivo em `src/` alterado

## Gaps fechados

- C1 pedia a ordem completa do comparador; a prova HTTP só cobria “local mais longe”
- C3 não exigia `inObservation`/`lastResort`; `lastResort` no nearby não é o overlay do discover
- C4 omitia página 20
- C5 página 2 podia passar com cursor de distância se a fixture coincidisse com a ordem local
- C6 não exigia VERSION 2 com ranking desligado
- C7 não lia o yaml de produção nem o kill switch de env; yaml de teste precisa continuar `false`
- C8 usava `NearbyV2V1HttpPostgresTest` com flag de teste desligada e um unitário Mockito
- Surface/Flow diziam 204 na lista vazia; o controller nearby devolve 200 com `places: []`
- `@InjectMocks` sem default Java `false` quebraria `GetNearbyPlacesServiceTest` e `HardExclusionListsTest`
- README sem `VOY_PLACES_V2_NEARBY_ENABLED`

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `specs/82-nearby-ranking/plan.md` | Cursor da ordem local, contrato 200/204, provas HTTP, default Java da flag, README |
| `specs/82-nearby-ranking/checks.md` | C1–C13 com provas que falham se o comportamento sumir |
| `docs/obsidian/Sessions/2026-12-31-issue-82-nearby-ranking-lean-checks.md` | Sessão desta conferência |
| `docs/obsidian/Work Items/Bugs/ISSUE-82.md` | Link da sessão nova |
| `docs/obsidian/CURRENT_WORK.md` | Próximo passo da #82 |

## Próximo passo

Implementar o Landing numa sessão nova. Sem pull request.
