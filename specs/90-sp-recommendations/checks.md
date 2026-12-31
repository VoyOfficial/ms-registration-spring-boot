# Checks — Recomendações vazias em São Paulo (Issue #90)

## Coverage

Um item por critério do plano. Nada do Criteria fica sem check. Nada entra aqui sem estar no Criteria.

- [ ] C1: `GET /v1/places/recommendations?latitude=-23.5614&longitude=-46.6559` sem patrocinado ativo no teto de expansão responde **404** com `não encontrado` (`error.places.recommendation.not.found`).
  - Prova: `./mvnw test -Dtest=RecommendedPlacesEmptyPathHttpPostgresTest#saoPauloWithoutSponsorsReturns404`

- [ ] C2: A mesma chamada em Gramado (`-29.3746,-50.8764`) continua **200** com patrocinados do seed V21/V22, ordenados por ranking e distância.
  - Prova: `./mvnw test -Dtest=RecommendedPlacesEmptyPathHttpPostgresTest#gramadoSeedStillReturns200SortedByRankingThenDistance`

- [ ] C3: Lugar orgânico em SP (`status=false` ou sem `end_recommendation`) **não** entra na resposta, com seed desligado.
  - Prova: `./mvnw test -Dtest=RecommendedPlacesEmptyPathHttpPostgresTest#organicSaoPauloPlacesStayOutWhenSeedDisabled && ./mvnw test -Dtest=SponsoredOnlyRecommendationTest`

- [ ] C4: Caminho vazio faz **uma** leitura de candidatos no teto de expansão vigente e **não** percorre os raios 10→50 km.
  - Prova: `./mvnw test -Dtest=GetRecommendedPlacesServiceTest#emptyPathReadsOnceAtExpansionCeiling`

- [ ] C5: A leitura de candidatos de recomendação **não** carrega `place_photos`. Foto principal entra só nos itens da página 200.
  - Prova: `./mvnw test -Dtest=RecommendedPlacesEmptyPathHttpPostgresTest#candidateQueryDoesNotLoadPhotosAndPageHydratesPhoto`

- [ ] C6: Com pelo menos um patrocinado ativo e contagem abaixo de `minimumPlaces`, o loop de expansão **continua**. O teto versus `range` pedido permanece o de `develop` até a #93.
  - Prova: `./mvnw test -Dtest=GetRecommendedPlacesServiceTest#shouldExpandBoundingBoxWhenInitialRadiusHasInsufficientPlaces`

- [ ] C7: Seed V2.1 desligado: nenhum `VOY_RECOMMENDED`. Seed ligado: política atual intacta; lista final vazia ainda 404.
  - Prova: `./mvnw test -Dtest=NearbyV2SeedHttpPostgresTest,RecommendationSeedPolicyTest,SponsoredOnlyRecommendationTest`

- [ ] C8: Primeira página vazia → 404; `nextPageToken` além do total → 200 com `places` vazio. Token inválido continua o comportamento atual.
  - Prova: `./mvnw test -Dtest=PlaceControllerTest#shouldReturn404WhenNoRecommendedPlacesFound,PlaceControllerTest#shouldReturn200WithEmptyPlacesWhenPaginationOffsetExceedsTotal,GetRecommendedPlacesServiceTest`

- [ ] C9: ITs desta issue sobem Postgres com Flyway real. H2, memória e Mockito não são a única prova.
  - Prova: `./mvnw test -Dtest=RecommendedPlacesEmptyPathHttpPostgresTest` (datasource `NearbyV2PostgresSupport` / `IT_DATASOURCE_*`, Flyway ligado, `ddl-auto=none`)

- [ ] C10: `./mvnw clean verify` verde. `ArchitectureFitnessTest` e `OpenApiDocsSmokeTest` verdes. OpenAPI de `/recommendations` segue com 404.
  - Prova: `./mvnw clean verify && ./mvnw test -Dtest=ArchitectureFitnessTest,OpenApiDocsSmokeTest`

- [ ] C11: Nenhuma migration V1–V46 editada. Sem V47 nesta entrega, salvo a condição da decisão D. Sem seed novo de São Paulo.
  - Prova: `git diff --name-only origin/develop...HEAD` sem `V1`–`V46` e sem seed SP; `git diff origin/develop...HEAD -- src/main/resources/db/migration` vazio enquanto a decisão D.1 valer

- [ ] C12: #85, #86, #87 e #93 não são implementadas aqui. Diff de `GetRecommendedPlacesService` fica no probe vazio, na porta sem foto e na hidratação da página.
  - Prova: inspeção do diff de `GetRecommendedPlacesService.java` — `decodeOffset` intacto; sem validação nova de lat/lon, `pageSize` ou `range`; loop de expansão permanece para lista incompleta

- [ ] C13: Código de produção novo ou editado sem comentário nem javadoc de comportamento. Nenhum arquivo do Landing passa de 1000 linhas.
  - Prova: inspeção dos arquivos do Landing; `wc -l` em cada arquivo Java tocado ≤ 1000

## Lean-checks do plano

- Criteria 1–13 têm C1–C13.
- Diagnóstico: 404 é contrato; latência é o bug (expansão 10→50 km + caixa genérica + foto de orgânico).
- Decisões A–G adotadas em 31/12/2026 estão em Problem, Flow, Impact, Surface, Landing, Criteria e Decisões acordadas.
- Overlap com #93: teto do probe = teto do loop vigente; esta branch não corrige `range`.
- ITs contra Postgres + Flyway real; H2 de `RecommendedPlacesIntegrationTest` não fecha C1–C5 nem C9.

## Handoff

- Plano: specs/90-sp-recommendations/plan.md
- Landing: `GetRecommendedPlacesService`, `PlaceRepository.findActiveRecommendedPlacesWithinBoundingBox`, `PlaceJpaRepository`, `RelationalPlaceRepository.toListWithoutPhotos`, `findPlacesByIds` na página, `RecommendedPlacesEmptyPathHttpPostgresTest`, `GetRecommendedPlacesServiceTest`
- Fora de escopo: #85/#86/#87/#93, seed SP, seed V2.1 ligado, fotos #98, registro Canela #96, V1–V46, PR
- Verificador: `/speckit.verify` numa sessão que não implementou este código
- Implementação: sessão seguinte; esta sessão só fecha o plano e os checks
