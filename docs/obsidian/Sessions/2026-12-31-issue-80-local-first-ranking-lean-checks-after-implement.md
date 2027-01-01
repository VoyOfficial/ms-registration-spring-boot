---
type: session
date: 2026-12-31
workitems: [ISSUE-80]
tags: [session, bugfix, place, nearby, v2, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-80]]
parent_session: [[2026-12-31-issue-80-local-first-ranking-implement]]
---

# Session: Issue 80 — lean-checks depois da implementação

## Objetivo

Rodar `/speckit.lean-checks` numa sessão nova sobre `fix/80-local-first-ranking` em `509151e799c12d2b7d113004c85be5ff097d15fc`, depois do Landing. Conferir plano, checks, tasks e código. Só gravar mudança se a prova de algum Criteria não falhasse na regressão. Sem pull request.

## Completado

- [x] Issue #80, `plan.md`, `checks.md` e `tasks.md` lidos; C1–C14 batem com o Landing
- [x] Código de ranking, filtro de visita e recompute conferido; V1–V46 intactas
- [x] Provas de Coverage verdes em `509151e`; mutação mostrou ITs que não falhavam
- [x] Provas reforçadas em `a615de0`; `./mvnw clean verify` verde: Surefire 586, Failsafe 60, 2 skipped
- [x] Sem migration nova; código de produção intacto nesta conferência

## Gaps fechados

- C1 não provava vínculo `place_source_link`: lugar Google com link OSM agora entra no IT e precisa vir antes do só-Google
- C4/C5: McDonald's estava mais longe e sem score, então o IT passava mesmo sem detector de rede
- C10: o café Google ainda tinha `local_score` 0.8; o ranking ao vivo agora é cobrado com scores nulos
- Nearby C7/C8 só cobria hotel e `locality`; o IT passou a dropar linha sem tipo e cidade pelo nome
- C9: nearby sem `radius` agora afirma o default de 5 km

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `src/test/java/br/voy/application/controller/LocalFirstRankingHttpPostgresTest.java` | Fixture com scores nulos, rede mais perto, vínculo OSM, FSQ e curador |
| `src/test/java/br/voy/application/controller/NearbyVisitFilterHttpPostgresTest.java` | Cidade pelo nome, linha sem tipo e default 5 km |
| `src/test/java/br/voy/domain/service/ChainPlaceDetectorTest.java` | `bk` como palavra inteira |
| `src/test/java/br/voy/domain/service/LocalPlaceSignalsTest.java` | `is_chain=true` zera `hidden`/`value` |
| `docs/obsidian/Sessions/2026-12-31-issue-80-local-first-ranking-lean-checks-after-implement.md` | Sessão desta conferência |
| `docs/obsidian/Work Items/Bugs/ISSUE-80.md` | Link da sessão nova |
| `docs/obsidian/CURRENT_WORK.md` | #80 aponta para estes lean-checks |

## Relacionado

- [[ISSUE-80]]
- [[ISSUE-67]]
- [[Modules/place]]
- [[2026-12-31-issue-80-local-first-ranking-implement]]
- [[2026-12-31-issue-80-local-first-ranking-lean-checks]]

## Próximo passo

`/speckit.verify` numa sessão que não escreveu o código nem estas provas. Sem pull request.
