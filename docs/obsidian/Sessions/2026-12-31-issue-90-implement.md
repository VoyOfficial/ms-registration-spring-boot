---
type: session
date: 2026-12-31
workitems: [ISSUE-90]
tags: [session, bug, place, recommendations, implement]
status: in-progress
parent_workitem: [[ISSUE-90]]
parent_session: [[2026-12-31-issue-90-lean-checks]]
---

# Session: Issue 90 — implementar o caminho vazio rápido

## Objetivo

Rodar `/speckit.tasks` e `/speckit.implement` em `fix/90-sp-recommendations` a partir do plano e dos checks conferidos. Sem pull request, sem `/speckit.verify`.

## Completado

- [x] `git pull --ff-only` — branch já em `8db9af8`
- [x] `specs/90-sp-recommendations/tasks.md` (T001–T019)
- [x] Porta `findActiveRecommendedPlacesWithinBoundingBox` sem foto; default `List.of()`
- [x] Probe no teto; seed off → 404; seed on → `finish`; loop de expansão permanece; fotos só na página
- [x] ITs Postgres/Flyway: SP 404, Gramado 200, orgânicos SP, foto da página, porta sem `place_photos`
- [x] Stubs retargetados; `GetRecommendedPlacesServiceTest` em 965 linhas depois do corte de duplicação
- [x] `./mvnw clean verify`: Surefire 584/0/0/0, Failsafe 60/0/0/2
- [x] Sem migration; #93 não implementada
- [x] Push em `fix/90-sp-recommendations` até `193e69e`

## Commits

- `452b796` — `specs/90-sp-recommendations/tasks.md`
- `2a6622b` — probe vazio, porta sem foto, ITs Postgres
- `193e69e` — duplicação do range abaixo do gate jscpd (`generatePlaceListB` reusa `generatePlaceList`; fixture de setup)

## Arquivos

| Arquivo | Mudança |
| --- | --- |
| `specs/90-sp-recommendations/tasks.md` | Tarefas da implementação |
| `src/main/java/br/voy/domain/repository/PlaceRepository.java` | Porta nova |
| `src/main/java/br/voy/domain/service/GetRecommendedPlacesService.java` | Probe, loop sem foto, hidratação da página |
| `src/main/java/br/voy/infrastructure/repository/jpa/PlaceJpaRepository.java` | Query de patrocínio ativo |
| `src/main/java/br/voy/infrastructure/repository/relational/RelationalPlaceRepository.java` | Porta sem foto |
| `src/test/java/br/voy/testsupport/RecommendedPlacesServiceFixture.java` | Setup compartilhado dos testes de recomendação |
| Testes novos e retarget de stubs | C1–C13 |
| `docs/changes/2026-12-31-recommendations-empty-path.md` | Registro da mudança |

## Desvios

- `setup-tasks.sh` pede `spec.md`; as tarefas saíram do plano lean e dos checks.
- Probe não vazio ainda roda o loop a partir do raio inicial, para preservar quem entra na lista.
- Expansão continua sem teto no `range` pedido (#93).

## Próximo passo

`/speckit.verify` numa sessão que não implementou este código. Sem pull request.
