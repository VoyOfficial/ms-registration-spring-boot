---
type: session
date: 2026-12-31
workitems: [ISSUE-80]
tags: [session, bugfix, place, nearby, v2, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-80]]
parent_session: [[2026-12-31-issue-80-local-first-ranking-fix-round-2]]
---

# Session: Issue 80 — lean-checks depois do fix round 2

## Objetivo

Rodar `/speckit.lean-checks` numa sessão nova sobre `fix/80-local-first-ranking` em `273a14c0166da00a48b535379630a3171b5cd313`. Conferir plano, checks, tasks e código, inclusive a regra de breadcrumb FSQ. Só gravar mudança se a prova de algum Criteria não falhasse na regressão. Sem pull request.

## Completado

- [x] Issue #80, `plan.md`, `checks.md` e `tasks.md` lidos contra o código em `273a14c`
- [x] Ranking, filtro de visita, breadcrumb FSQ e recompute conferidos; V1–V46 intactas
- [x] Mutação mostrou provas que não falhavam: CADASTUR, museu/mirante/parque temático e breadcrumb FSQ no nearby
- [x] Provas reforçadas em `bf7cbc7`; Coverage passou a citar `Classe#metodo`
- [x] `./mvnw clean verify` verde: Surefire 590, Failsafe 60, 2 skipped
- [x] jscpd 6,94% no range; código de produção intacto nesta conferência

## Gaps fechados

- C1 não provava `origin=CADASTUR`: o IT agora exige o café Cadastur mais longe antes do só-Google, com `isLocal=false`
- C6 só observava `tourist_attraction`: museu, mirante e parque temático entram em `LocalPlaceSignalsTest`
- C7 nearby não listava breadcrumb FSQ: o IT nearby agora mantém `Dining and Drinking > Restaurant > Fried Chicken Joint`
- Plano, checks e tasks passaram a registrar a regra de breadcrumb FSQ

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `src/test/java/br/voy/application/controller/LocalFirstRankingHttpPostgresTest.java` | Café CADASTUR no ranking e `isLocal=false` |
| `src/test/java/br/voy/application/controller/NearbyVisitFilterHttpPostgresTest.java` | Breadcrumb FSQ permanece no nearby default |
| `src/test/java/br/voy/domain/service/LocalPlaceSignalsTest.java` | Observação de museu, mirante e parque temático |
| `src/test/java/br/voy/domain/service/VisitPlacePolicyTest.java` | Museu, mirante e parque temático continuam visita |
| `specs/80-local-first-ranking/plan.md` | Breadcrumb FSQ no Landing e no Criteria 7 |
| `specs/80-local-first-ranking/checks.md` | Provas nomeadas e C7 com breadcrumb FSQ |
| `specs/80-local-first-ranking/tasks.md` | T003, T007 e T019 citam breadcrumb FSQ |
| `docs/obsidian/Sessions/2026-12-31-issue-80-local-first-ranking-lean-checks-after-fix-round-2.md` | Sessão desta conferência |
| `docs/obsidian/Work Items/Bugs/ISSUE-80.md` | Link da sessão nova |
| `docs/obsidian/CURRENT_WORK.md` | #80 aponta para estes lean-checks |

## Relacionado

- [[ISSUE-80]]
- [[ISSUE-67]]
- [[Modules/place]]
- [[2026-12-31-issue-80-local-first-ranking-fix-round-2]]
- [[2026-12-31-issue-80-local-first-ranking-lean-checks-after-implement]]

## Próximo passo

`/speckit.verify` numa sessão que não escreveu o código nem estas provas. Sem pull request.
