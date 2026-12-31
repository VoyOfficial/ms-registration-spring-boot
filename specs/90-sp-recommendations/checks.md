# Checks — Recomendações vazias em São Paulo (Issue #90)

## Coverage

Um item por critério do plano. Nada do Criteria fica sem check. Nada entra aqui sem estar no Criteria.

- [x] C1: `GET /v1/places/recommendations?latitude=-23.5614&longitude=-46.6559` sem patrocinado ativo no teto de expansão responde **404** com `não encontrado` (`error.places.recommendation.not.found`).
  - Prova: `./mvnw test -Dtest=RecommendedPlacesEmptyPathHttpPostgresTest#saoPauloWithoutSponsorsReturns404` (status 404 e corpo `não encontrado`)

- [x] C2: A mesma chamada em Gramado (`-29.3746,-50.8764`) continua **200** com patrocinados do seed V21/V22, ordenados por ranking e distância.
  - Prova: `./mvnw test -Dtest=RecommendedPlacesEmptyPathHttpPostgresTest#gramadoSeedStillReturns200SortedByRankingThenDistance`

- [x] C3: Lugar orgânico em SP (`status=false` ou sem `end_recommendation`) **não** entra na resposta, com seed desligado.
  - Prova: `./mvnw test -Dtest=RecommendedPlacesEmptyPathHttpPostgresTest#organicSaoPauloPlacesStayOutWhenSeedDisabled,SponsoredOnlyRecommendationTest`

- [x] C4: Com seed desligado, caminho vazio faz **uma** leitura de candidatos no teto de expansão vigente, aplica os mesmos filtros Java do loop e **não** percorre os raios 10→50 km. Com seed ligado, probe vazio **não** pula `finish`.
  - Prova: `./mvnw test -Dtest=GetRecommendedPlacesEmptyPathTest` (uma chamada à porta nova no teto; zero expansão 10→50; seed ligado com probe vazio ainda preenche ou 404 pela política atual). `GetRecommendedPlacesServiceTest` não ganha método novo.

- [x] C5: A leitura de candidatos de recomendação **não** carrega `place_photos`. Foto principal entra só nos itens da página 200, via `findPlacesByIds`.
  - Prova: `./mvnw test -Dtest=RecommendedPlacesCandidatePostgresTest` (porta nova no schema Flyway: orgânico de SP fora, candidatos sem `place_photos`, `findPlacesByIds` hidrata foto) **e** `./mvnw test -Dtest=RecommendedPlacesEmptyPathHttpPostgresTest#gramadoPageStillHydratesPrincipalPhoto`

- [x] C6: Com pelo menos um patrocinado ativo e contagem abaixo de `minimumPlaces`, o loop de expansão **continua**. O probe no teto é a primeira leitura. O teto versus `range` pedido permanece o de `develop` até a #93.
  - Prova: `./mvnw test -Dtest=GetRecommendedPlacesServiceTest#shouldExpandBoundingBoxWhenInitialRadiusHasInsufficientPlaces` (stub/verify na porta nova; `atLeast(2)` leituras depois do probe)

- [x] C7: Seed V2.1 desligado: nenhum `VOY_RECOMMENDED`. Seed ligado: política atual intacta; lista final vazia ainda 404.
  - Prova: `./mvnw test -Dtest=NearbyV2SeedHttpPostgresTest,RecommendationSeedPolicyTest,SponsoredOnlyRecommendationTest`

- [x] C8: Primeira página vazia → 404; `nextPageToken` além do total → 200 com `places` vazio. Token inválido continua o comportamento atual.
  - Prova: `./mvnw test -Dtest=PlaceControllerTest#shouldReturn404WhenNoRecommendedPlacesFound,PlaceControllerTest#shouldReturn200WithEmptyPlacesWhenPaginationOffsetExceedsTotal,GetRecommendedPlacesServiceTest`

- [x] C9: ITs desta issue sobem Postgres com Flyway real. H2, memória e Mockito não são a única prova.
  - Prova: `./mvnw test -Dtest=RecommendedPlacesEmptyPathHttpPostgresTest` (datasource `NearbyV2PostgresSupport` / `IT_DATASOURCE_*`, Flyway ligado, `ddl-auto=none`)

- [x] C10: `./mvnw clean verify` verde. `ArchitectureFitnessTest` e `OpenApiDocsSmokeTest` verdes. OpenAPI de `/recommendations` segue com 404.
  - Prova: `./mvnw clean verify && ./mvnw test -Dtest=ArchitectureFitnessTest,OpenApiDocsSmokeTest`

- [x] C11: Nenhuma migration V1–V46 editada. Sem V47 nesta entrega, salvo a condição da decisão D. Sem seed novo de São Paulo.
  - Prova: `git diff --name-only origin/develop...HEAD` sem `V1`–`V46` e sem seed SP; `git diff origin/develop...HEAD -- src/main/resources/db/migration` vazio enquanto a decisão D.1 valer

- [x] C12: #85, #86, #87 e #93 não são implementadas aqui. Diff de `GetRecommendedPlacesService` fica no probe vazio, na porta sem foto e na hidratação da página.
  - Prova: inspeção do diff de `GetRecommendedPlacesService.java` — `decodeOffset` intacto; sem validação nova de lat/lon, `pageSize` ou `range`; loop de expansão permanece para lista incompleta; teto do probe = teto do loop vigente

- [x] C13: Código de produção novo ou editado sem comentário nem javadoc de comportamento. Nenhum arquivo do Landing passa de 1000 linhas, salvo `GetRecommendedPlacesServiceTest.java` (1206, aceito como está e sem crescer).
  - Prova: inspeção dos arquivos do Landing; `wc -l` ≤ 1000 em cada arquivo Java tocado, exceto `GetRecommendedPlacesServiceTest.java`; `wc -l` desse arquivo ≤ 1206

## Lean-checks do plano

- Criteria 1–13 têm C1–C13.
- Diagnóstico: 404 é contrato; latência é o bug (expansão 10→50 km + caixa genérica + foto de orgânico). Confirmado em `GetRecommendedPlacesService.findActiveRecommendedPlaces` (loop 136–163) e `RelationalPlaceRepository.findPlacesWithinBoundingBox` → `toListWithPrincipalPhoto`.
- Código vigente: raios 10, 15, …, 50 (9 consultas) com default 10 / passo 5 / teto 50; `scorePlace` já descarta haversine acima do raio corrente; `decodeOffset` engole token inválido (#86); `pageSize`/`range` não positivos caem no default (#87); lat/lng fora da faixa segue até 404 (#85).
- Seed ligado: lista patrocinada vazia **não** 404 antes de `finish` (`SponsoredOnlyRecommendationTest#seedRunsBeforeTheEmptySponsoredListFails`). Probe vazio no teto não pode pular essa política.
- Mockito não executa default de `PlaceRepository`. Landing inclui retarget de `GetRecommendedPlacesServiceTest`, `SponsoredOnlyRecommendationTest`, `GetRecommendedPlacesDefaultWindowTest` e `HardExclusionListsTest`. Default da porta nova é `List.of()`, sem delegar à caixa com foto.
- `GetRecommendedPlacesServiceTest.java` tem 1206 linhas: aceito como está, sem método novo.
- Overlap com #93: teto do probe = teto do loop vigente; esta branch não corrige `range` nem adiciona haversine extra.
- #85/#86/#87: validação e `decodeOffset` intocados.
- ITs contra Postgres + Flyway real; H2 de `RecommendedPlacesIntegrationTest` (`src/test/resources/application.yaml`, Flyway off) não fecha C1–C5 nem C9.
- Sem migration: V46 é a última; índice V30 `idx_place_visibility_lat_lon` já existe. Sem seed SP. `ABSOLUTE_PEAK_CAP` 450 intocado.

## Handoff

- Plano: specs/90-sp-recommendations/plan.md
- Landing: `GetRecommendedPlacesService`, `PlaceRepository.findActiveRecommendedPlacesWithinBoundingBox`, `PlaceJpaRepository`, `RelationalPlaceRepository.toListWithoutPhotos`, `findPlacesByIds` na página, `MapPlaceRepository`, `RecommendedPlacesServiceFixture` (setup Mockito compartilhado de `GetRecommendedPlacesEmptyPathTest` e `SponsoredOnlyRecommendationTest`), `GetRecommendedPlacesEmptyPathTest`, `RecommendedPlacesEmptyPathHttpPostgresTest`, retarget de stubs em `GetRecommendedPlacesServiceTest` / `SponsoredOnlyRecommendationTest` / `GetRecommendedPlacesDefaultWindowTest` / `HardExclusionListsTest`
- Fora de escopo: #85/#86/#87/#93, seed SP, seed V2.1 ligado, fotos #98, registro Canela #96, V1–V46, crescer `GetRecommendedPlacesServiceTest`, PR
- Verificador: `/speckit.verify` numa sessão que não implementou este código
- Implementação: sessão seguinte; esta sessão só fecha o plano e os checks
