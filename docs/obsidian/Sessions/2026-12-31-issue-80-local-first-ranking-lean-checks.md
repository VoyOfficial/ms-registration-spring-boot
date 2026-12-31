---
type: session
date: 2026-12-31
workitems: [ISSUE-80]
tags: [session, bugfix, place, nearby, v2, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-80]]
parent_session: [[2026-12-31-issue-80-local-first-ranking-lean-plan]]
---

# Session: Issue 80 — lean-checks independente do plano

## Objetivo

Rodar `/speckit.lean-checks` numa sessão nova sobre `fix/80-local-first-ranking` em `d2b3eb98bbf2a342e81fb790b59b0d3b8d602785`. Conferir `specs/80-local-first-ranking/plan.md` e `checks.md` contra a issue #80, o código em `develop` @`6fcf079` e os gates do repositório. Sem código de produção, sem pull request.

## Completado

- [x] Plano e checks C1–C14 lidos; issue #80 e irmãs #81–#99 conferidas
- [x] Causas do plano batem com `LocalPlaceSignals`, `LocalScoreCalculator`, `LocalRelevanceComparator`, `GoogleFallbackTypes.matches`, `GetNearbyPlacesService` e a flag `nearby-enabled` não lida
- [x] Gaps reais fechados no plano e nos checks
- [x] Nenhum arquivo em `src/` alterado

## Gaps fechados

- Zerar só `hidden`/`value` deixava LocalScore persistível pelo sinal de hotspot
- Grupo único “demais” fazia Google mais perto vencer OSM sem score
- `PlaceNameNormalizer` transforma `McDonald's` em `mcdonald s`; token `mcdonalds` sozinho não casava
- Token `bk` por substring pegaria `bank`
- Cidade “Gramado” não casa com o seed `Gramado e Canela`; São Paulo e Porto Alegre não têm destino
- Apartamento e condomínio do QA não estavam explícitos no filtro
- Linha sem tipo continuaria na lista default
- `LocalPlaceSignals.inObservation` hoje exige hotspot; D6 precisa do tipo de atração
- Fixture `insertPlace` grava OSM sem `category`/`google_types`

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `specs/80-local-first-ranking/plan.md` | Gaps de score, grupo, detector, cidade e filtro |
| `specs/80-local-first-ranking/checks.md` | C1–C8 alinhados aos critérios corrigidos |
| `docs/obsidian/Sessions/2026-12-31-issue-80-local-first-ranking-lean-checks.md` | Sessão desta conferência |
| `docs/obsidian/Work Items/Bugs/ISSUE-80.md` | Link da sessão nova |
| `docs/obsidian/CURRENT_WORK.md` | #80 aponta para estes lean-checks |

## Relacionado

- [[ISSUE-67]]
- [[ISSUE-80]]
- [[Modules/place]]
- [[2026-12-31-issue-80-local-first-ranking-lean-plan]]

## Próximo passo

Implementar o Landing de `specs/80-local-first-ranking/plan.md` numa sessão nova. Depois `/speckit.verify` numa sessão que não escreveu o código. Sem pull request.
