---
type: session
date: 2027-01-01
workitems: [ISSUE-93]
tags: [session, bugfix, place, recommendations, fix]
status: in-progress
parent_workitem: [[ISSUE-93]]
parent_session: [[2027-01-01-issue-93-recommendations-radius-code-review]]
---

# Session: Issue 93 — fix round 2

## Objetivo

Desfazer o desvio do gate de duplicação em `GetRecommendedPlacesRadiusTest` e baixar o jscpd de `1f7f606..HEAD` abaixo de 7% com reuso real. Código de produção permanece aprovado. Sem pull request e sem `/speckit.verify`.

## Completado

- [x] Imports curtos e campos `placeRepository`, `userSavedPlaceRepository`, `currentUserPort` de volta em `GetRecommendedPlacesRadiusTest`
- [x] Fixture `RecommendedPlacesServiceFixture` e `RecommendedPlaceFixtures` reutilizadas pelos testes de recomendação
- [x] Helpers extraídos em `GetRecommendedPlacesServiceTest` (stub, lista, asserts, builder inativo)
- [x] `@DisplayName` do teto descreve `PlaceSearchRangeExceededException`
- [x] `// cenary` vazio removido de `RecommendedPlacesRadiusHttpPostgresTest`
- [x] jscpd `1f7f606..HEAD`: antes 6,91% (3 arquivos, com FQCN); depois 4,17% (8 arquivos)
- [x] `./mvnw clean verify` verde: Surefire 586/0/0/0, Failsafe 60/0/0/2

## Decisões técnicas

- Setup de `GetRecommendedPlacesService` vive em `RecommendedPlacesServiceFixture.applyDefaultConfig`.
- Coordenadas e o patrocinado de Gramado vivem em `RecommendedPlaceFixtures`.
- Produção (`GetRecommendedPlacesService`, `PlaceController`) não muda neste round.

## Arquivos

| Arquivo | Mudança |
| --- | --- |
| `src/test/java/br/voy/testsupport/RecommendedPlacesServiceFixture.java` | Setup compartilhado do serviço |
| `src/test/java/br/voy/testsupport/RecommendedPlaceFixtures.java` | Coordenadas e Place patrocinado |
| `src/test/java/br/voy/domain/service/GetRecommendedPlacesRadiusTest.java` | Imports curtos, nomes canônicos, DisplayName |
| `src/test/java/br/voy/domain/service/GetRecommendedPlacesServiceTest.java` | Fixture e helpers |
| `src/test/java/br/voy/domain/service/GetRecommendedPlacesDefaultWindowTest.java` | Fixture |
| `src/test/java/br/voy/domain/service/SponsoredOnlyRecommendationTest.java` | Fixture |
| `src/test/java/br/voy/domain/service/HardExclusionListsTest.java` | Fixture |
| `src/test/java/br/voy/application/controller/RecommendedPlacesRadiusHttpPostgresTest.java` | Coordenadas compartilhadas; marcadores |

## Relacionado

- [[ISSUE-93]]
- [[Modules/place]]

## Próximo passo

`/speckit.verify` numa sessão que não implementou este código. Sem pull request.
