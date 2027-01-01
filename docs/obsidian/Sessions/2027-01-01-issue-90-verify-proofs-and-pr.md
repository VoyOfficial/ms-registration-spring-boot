---
type: session
date: 2027-01-01
workitems: [ISSUE-90]
tags: [session, bug, place, recommendations, verify, pr]
status: in-progress
parent_workitem: [[ISSUE-90]]
parent_session: [[2026-12-31-issue-90-implement]]
---

# Session: Issue 90 — provas do caminho vazio e PR #112

## Objetivo

Registrar o que entrou depois de `193e69e`: Landing da fixture no spec, provas mais rígidas de C3/C4/C6, corte de duplicação nos testes, HEAD `2e3c76e` e abertura do PR #112.

## Completado

- [x] `RecommendedPlacesServiceFixture` no Landing de `plan.md`, `checks.md` e `tasks.md`
- [x] C3: orgânico de SP com `end_recommendation` NULL também fica fora (HTTP e porta de candidatos)
- [x] C4: caminho vazio em SP verifica **uma** leitura no teto
- [x] C6: expansão com probe não vazio captura três caixas; span do probe > primeiro loop; loop cresce
- [x] Gramado: ranking nulo empata por último, depois distância
- [x] Helpers `assertSaoPauloEmptyPathReadsOnce` e `assertKeepsFiveAndDrops` (jscpd)
- [x] `GetRecommendedPlacesServiceTest.java` em 959 linhas
- [x] PR #112 aberto contra `develop` a partir de `fix/90-sp-recommendations` @ `2e3c76e`
- [x] Revisão de segurança do PR #112: nenhum finding MEDIUM+

## Commits

- `5459229` — fixture no Landing
- `f547418` — provas de caminho vazio e expansão
- `2e3c76e` — helpers duplicados colapsados

## Arquivos

| Arquivo | Mudança |
| --- | --- |
| `specs/90-sp-recommendations/plan.md` | Fixture no Landing |
| `specs/90-sp-recommendations/checks.md` | Fixture no Landing; C6 ainda cita `atLeast(2)` |
| `specs/90-sp-recommendations/tasks.md` | Fixture no Landing |
| `src/test/java/br/voy/application/controller/RecommendedPlacesEmptyPathHttpPostgresTest.java` | Ranking nulo; orgânico windowless |
| `src/test/java/br/voy/domain/service/GetRecommendedPlacesEmptyPathTest.java` | Uma leitura no teto |
| `src/test/java/br/voy/domain/service/GetRecommendedPlacesServiceTest.java` | Três caixas + helper de exclusão |
| `src/test/java/br/voy/infrastructure/repository/relational/RecommendedPlacesCandidatePostgresTest.java` | Windowless fora da porta |

## Desvios

- `checks.md` C6 ainda descreve `atLeast(2)`; o teste pede três caixas e raio crescente.
- Probe seguido do loop continua o desenho até a #93.

## Próximo passo

Merge do PR #112 em `develop`. Overlap com #93: teto da sonda = teto do loop. Opcional: alinhar o texto de C6 ao `times(3)`.
