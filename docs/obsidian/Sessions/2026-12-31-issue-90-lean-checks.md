---
type: session
date: 2026-12-31
workitems: [ISSUE-90]
tags: [session, place, recommendations, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-90]]
parent_session: [[2026-12-31-issue-90-sp-recommendations-lean-plan]]
---

# Session: Issue 90 — lean-checks do plano de recomendações em São Paulo

## Objetivo

Rodar `/speckit.lean-checks` numa sessão nova sobre `fix/90-sp-recommendations` em `ca29ab48a15135444fc1db14a3ed8d5744ddba3e`. Conferir `specs/90-sp-recommendations/plan.md` e `checks.md` contra a issue #90, o código vigente e as irmãs #85, #86, #87 e #93. Sem código de produção, sem pull request.

## Completado

- [x] Plano conferido: 404 é contrato; o bug é a expansão 10→50 km com caixa genérica e foto de orgânico
- [x] Gaps reais fechados no plano e nos checks
- [x] Compatibilidade com #85, #86, #87 e #93 reconfirmada
- [x] Nenhum arquivo em `src/` alterado

## Gaps fechados no plano

- Probe vazio no teto não pode 404 antes de `finish` quando o seed V2.1 está ligado
- Default da porta nova não pode delegar a `findPlacesWithinBoundingBox` (hidrata foto); Mockito não chama default de interface
- `GetRecommendedPlacesServiceTest` (1206 linhas) não pode crescer; C4 ia acrescentar método nesse arquivo
- Landing omitia retarget de stubs em `SponsoredOnlyRecommendationTest`, `GetRecommendedPlacesDefaultWindowTest` e `HardExclusionListsTest`
- C5 só com HTTP não prova que a porta nova deixa de ler `place_photos`
- C13 com teto 1000 falharia no arquivo de 1206 linhas já aceito

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `specs/90-sp-recommendations/plan.md` | Flow, Landing, Criteria e decisão B alinhados aos gaps |
| `specs/90-sp-recommendations/checks.md` | C1–C13 derivados de novo, com provas executáveis |
| `docs/obsidian/Sessions/2026-12-31-issue-90-lean-checks.md` | Sessão desta conferência |
| `docs/obsidian/Work Items/Bugs/ISSUE-90.md` | Work item da #90 |
| `docs/obsidian/CURRENT_WORK.md` | Próximo passo da #90 |

## Próximo passo

Implementar o Landing numa sessão nova. Sem pull request nesta sessão.
