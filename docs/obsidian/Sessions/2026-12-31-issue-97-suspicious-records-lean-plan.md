---
type: session
date: 2026-12-31
workitems: [ISSUE-97]
tags: [session, bugfix, place, search, lean-plan]
status: in-progress
parent_workitem: [[ISSUE-97]]
parent_session: none
---

# Session: Issue 97 — lean-plan registro suspeito na busca

## Objetivo

Rodar `/speckit.lean-plan` para a #97 em `fix/97-suspicious-records` a partir de `develop` @ `6fcf079`. Só o plano e os checks. Sem código de produção, sem `/speckit.tasks`, sem `/speckit.implement`, sem pull request.

## Completado

- [x] Issue #97 lida (sem comentários). QA 31/12/2026 contra produção, `develop` @ `6fcf079`. Spec de contexto: `specs/67-v2-nearby-local-first/`
- [x] Work Item `ISSUE-97` não existia; sessão anterior desta issue não existia; `.graphify/GRAPH_REPORT.md` ausente
- [x] `specs/97-suspicious-records/plan.md` com Problem, Flow, Impact, Relations, Surface, Landing, Criteria e decisões A–G adotadas
- [x] `specs/97-suspicious-records/checks.md` com C1–C16 para `/speckit.verify`
- [x] Commit `4ae6c77` e push de `fix/97-suspicious-records`
- [x] Work Item `ISSUE-97` criado

## Decisões acordadas

- A: em `Mais avaliados`, a nota só ranqueia com `userRatingsTotal >= 10`; o lugar continua visível
- B: colapso na resposta da busca por mesmo `matchKey` e ≤ 50 m; sobrevivente = maior volume; sem fusão persistida e sem ação no par do QA
- C: JSON continua com `rating` e `userRatingsTotal` gravados
- D: exclusão dura e colapso só em `POST /v1/places/search`; nearby/discover ficam com #80/#82/#95
- E: hit Google que casa com sobrevivente publicado não chama `saveIfAbsent`; `OwnBasePlaceMatcher` global intacto
- F: nenhuma migration; V47 livre para irmãs (#96, #91)
- G: defaults 10 avaliações e 50 m em `voy.places.search.*`

## Sobreposição

- #80/#82 ranking local-first: fora deste Landing
- #95 duplicata PT/EN no discover: o colapso exige o mesmo `matchKey`, então não cobre esse par
- #96 seed `ChIJSpaceAdvCanelaTest01`: fora; esta issue não apaga linha por id
- #94/#86 paginação e token da busca: fora

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `specs/97-suspicious-records/plan.md` | Plano lean da #97 |
| `specs/97-suspicious-records/checks.md` | Checks C1–C16 |
| `docs/obsidian/Sessions/2026-12-31-issue-97-suspicious-records-lean-plan.md` | Sessão deste plano |
| `docs/obsidian/Work Items/Bugs/ISSUE-97.md` | Work Item novo |
| `docs/obsidian/CURRENT_WORK.md` | #97 entra em Active |

## Relacionado

- [[ISSUE-54]]
- [[ISSUE-67]]
- [[Modules/place]]
- [[2026-11-15-place-search-radius]]

## Próximo passo

Implementação numa sessão seguinte, a partir de `specs/97-suspicious-records/plan.md` e `checks.md`. Sem pull request neste passo.
