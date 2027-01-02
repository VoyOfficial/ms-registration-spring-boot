---
type: session
date: 2027-01-01
workitems: [ISSUE-97]
tags: [session, bugfix, place, search, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-97]]
parent_session: [[2027-01-01-issue-97-suspicious-records-fix-r4]]
---

# Session: Issue 97 — lean-checks independente da rodada 4

## Objetivo

Rodar `/speckit.lean-checks` numa sessão nova sobre `fix/97-suspicious-records` em `f52c8cb`, contra `develop` `6fcf079`. Conferir spec, plano, checks, Landing e provas contra o código. A rodada 4 exige que, se o fantasma já saiu numa página só de banco, a página seguinte devolva o vencedor Google ainda não mostrado, sem repetir o fantasma. Sem pull request.

## Completado

- [x] Issue #97 lida (sem comentários). Contrato real: query `place`/`latitude`/`longitude`
- [x] Código conferido: `groupAlreadyShown` olha só o id do candidato; `markGroupShown` grava o grupo emitido
- [x] Provas C1–C16, inclusive `pageTwoReturnsGoogleWinnerWhenGhostAlreadyFilledDbPage` em unidade e HTTP Postgres
- [x] Plano, checks e Landing alinhados com a paginação da rodada 4 e com `findExistingGooglePlaceIds`
- [x] Sem mudança de Java nesta sessão
- [x] `./mvnw clean verify` com `IT_DATASOURCE_*`: Surefire 612/0/0/0, Failsafe 60/0/0/2
- [x] Gate 2: `PlacesApiClientIT` live 4/0/0/0. Smoke HTTP live não rodou: não havia API local com mock desligado

## Gaps fechados

- Criteria 4, Flow e Landing não citavam a página só de banco nem o vencedor depois do fantasma já emitido
- Landing omitia `PlaceRepository.java`, `PlaceJpaRepository.java`, `RelationalPlaceRepository.java` (lookup `findExistingGooglePlaceIds`), `SearchSuspiciousRecordsPropertiesHttpPostgresTest.java` e `MapPlaceRepository.java`. Incluídos só em docs, sem mudança de produção.
- `checks.md` ainda dizia que a implementação ficava para a sessão seguinte

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `specs/97-suspicious-records/plan.md` | Flow, Criteria 4, Landing e próximo passo |
| `specs/97-suspicious-records/checks.md` | C4, Landing e handoff da conferência |
| `docs/obsidian/Sessions/2027-01-01-issue-97-suspicious-records-lean-checks-r4.md` | Sessão desta conferência |
| `docs/obsidian/Work Items/Bugs/ISSUE-97.md` | Link da sessão nova |
| `docs/obsidian/CURRENT_WORK.md` | Próximo passo da #97 |

## Relacionado

- [[ISSUE-54]]
- [[ISSUE-67]]
- [[ISSUE-95]]
- [[ISSUE-96]]
- [[ISSUE-98]]
- [[Modules/place]]

## Próximo passo

`/speckit.verify` numa sessão independente. Sem pull request.
