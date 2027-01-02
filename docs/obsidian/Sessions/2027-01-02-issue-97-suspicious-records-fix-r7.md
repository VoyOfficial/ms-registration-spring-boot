---
type: session
date: 2027-01-02
workitems: [ISSUE-97]
tags: [session, bugfix, place, search, verify-fix]
status: in-progress
parent_workitem: [[ISSUE-97]]
parent_session: [[2027-01-02-issue-97-suspicious-records-fix-r6]]
---

# Session: Issue 97 — rodada 7 sem prefetch do Google

## Objetivo

Tirar a segunda chamada ao Google no mesmo request, apontada na revisão de `6167eb9`. Sem PR novo.

## Completado

- [x] A busca chama o Google uma vez por request
- [x] Leftover continua no token da página Google atual
- [x] Exclusão consulta ids Google em lote
- [x] Provas da rodada 6 espelhadas na unidade
- [x] `./mvnw clean verify` verde

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `src/main/java/br/voy/domain/service/SearchPlacesService.java` | Um passo Google e lookup em lote |
| `src/test/java/br/voy/domain/service/SearchPlacesServiceTest.java` | Provas espelhadas e uma chamada Google |
| `src/test/java/br/voy/application/controller/SearchSuspiciousRecordsHttpPostgresSupport.java` | Helpers HTTP |
| `src/test/java/br/voy/application/controller/SearchSuspiciousRecordsHttpPostgresTest.java` | Paginação sem prefetch |
| `specs/97-suspicious-records/plan.md` | Flow da página Google seguinte |
| `specs/97-suspicious-records/checks.md` | Provas novas |

## Relacionado

- [[ISSUE-54]]
- [[ISSUE-67]]
- [[Modules/place]]

## Próximo passo

`/speckit.verify` numa sessão independente. Sem PR novo.
