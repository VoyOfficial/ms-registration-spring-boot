# Checks — Raio das recomendações respeita o `range` pedido

## Coverage

Um item por critério do plano. Nada do Criteria fica sem check. Nada entra aqui sem estar no Criteria.

- [x] C1: `GET /v1/places/recommendations?latitude=-30.0410&longitude=-51.2229&range=50` no schema Flyway com os seeds V21/V22 e `limitMaxBoundingBox=100` **não** devolve nenhum dos 11 patrocinados de Gramado/Canela. Com seed desligada a primeira página é **404**.
  - Prova: `./mvnw test -Dtest=RecommendedPlacesRadiusHttpPostgresTest#portoAlegreRange50DoesNotReturnGramadoSeeds` com `IT_DATASOURCE_*`. A classe chama `NearbyV2PostgresSupport.register` e `recreateAndMigrate`, mantém os 11 nomes V21 e liga `voy.services.places.limitMaxBoundingBox=100`. Com o default de teste 50 este caso já é 404 no código atual e **não** fecha C1.

- [x] C2: Toda recomendação devolvida tem distância haversine `<=` raio efetivo. `range=50` nunca inclui lugar a 79 km. Canto do bounding box além do raio sai pelo haversine.
  - Prova: `./mvnw test -Dtest=GetRecommendedPlacesRadiusTest#haversineDropsPlaceBeyondRequestedRange,GetRecommendedPlacesRadiusTest#boundingBoxCornerBeyondRangeIsDropped && ./mvnw test -Dtest=RecommendedPlacesRadiusHttpPostgresTest#gramadoRange10KeepsEveryDistanceWithinTenKm` (IT no Postgres migrado)

- [x] C3: Sem `range`, o raio efetivo é 10 km e também é teto duro. Porto Alegre sem `range`, com `limitMaxBoundingBox=100`, não recebe Gramado.
  - Prova: `./mvnw test -Dtest=RecommendedPlacesRadiusHttpPostgresTest#portoAlegreDefaultRangeDoesNotReturnGramadoSeeds` com `IT_DATASOURCE_*` e `limitMaxBoundingBox=100`. Com teto 50 a expansão atual também para antes de Gramado (~79 km) e o check passaria no bug.

- [x] C4: Em Gramado/Canela, o default 10 km continua **200** com patrocinados ativos locais do seed V21/V22 (os 11 ficam a ≤ 4,4 km de `-29.37855`, `-50.8744`). Ranking e paginação permanecem.
  - Prova: `./mvnw test -Dtest=RecommendedPlacesRadiusHttpPostgresTest#gramadoDefaultRangeStillReturnsLocalSponsoredPlaces` no Postgres migrado, seeds V21 intactos, **sem** `RecommendedPlacesTestData.seed()`. `RecommendedPlacesIntegrationTest` (H2) continua verde e **não** fecha C4.

- [x] C5: `findActiveRecommendedPlaces` faz uma única leitura de candidatos por request de busca, no raio efetivo (sem loop +5 km até o teto).
  - Prova: `./mvnw test -Dtest=GetRecommendedPlacesRadiusTest#searchUsesSingleBoundingBoxQuery`. Em `develop` atual a leitura é `findPlacesWithinBoundingBox`; depois do rebase na #90, a mesma prova usa a porta que a #90 tiver deixado.

- [x] C6: `range` acima de `limitMaxBoundingBox` continua **400**. O teto de produção (100) e o default yaml (50) não mudam de valor.
  - Prova: `./mvnw test -Dtest=GetRecommendedPlacesServiceTest#testGetRecommendedPlacesThrowsExceptionWhenRadiusExceedsLimit,RecommendedPlacesIntegrationTest#shouldReturn400WhenSearchRangeExceedsMaximum` e inspeção de `application.yaml` (`limitMaxBoundingBox` default 50) e `render.yaml` (`LIMIT_MAX_BOUNDING_BOX` 100)

- [x] C7: Lista vazia na primeira página continua **404** `error.places.recommendation.not.found`. Página além do fim continua **200** vazia.
  - Prova: `./mvnw test -Dtest=RecommendedPlacesRadiusHttpPostgresTest#portoAlegreRange50DoesNotReturnGramadoSeeds,RecommendedPlacesRadiusHttpPostgresTest#gramadoPagePastEndReturns200Empty` no Postgres migrado. O 404 afirma `não encontrado`. H2 de `RecommendedPlacesIntegrationTest` continua verde e **não** fecha C7.

- [x] C8: Seed V2.1, quando ligada, usa o mesmo raio efetivo do pedido; lugar com score alto fora do raio continua de fora. Com seed desligada, orgânico não entra.
  - Prova: `./mvnw test -Dtest=NearbyV2SeedHttpPostgresTest,SponsoredOnlyRecommendationTest,RecommendationSeedPolicyTest`

- [x] C9: Exclusões duras, janela de recomendação e `status` continuam valendo. Contrato #67 Criteria 13 intacto.
  - Prova: `./mvnw test -Dtest=HardExclusionListsTest,GetRecommendedPlacesDefaultWindowTest,SponsoredOnlyRecommendationTest,RecommendedPlacesIntegrationTest#shouldExcludeExpiredHardRockCafeFromRecommendations`

- [x] C10: OpenAPI de `range` descreve teto duro. `OpenApiDocsSmokeTest` afirma esse texto. `ApiDocumentationValidatorTest` verde.
  - Prova: `./mvnw test -Dtest=OpenApiDocsSmokeTest,ApiDocumentationValidatorTest,ArchitectureFitnessTest`. `OpenApiDocsSmokeTest` lê `/v3/api-docs/v1` e afirma que o parâmetro `range` de `GET /v1/places/recommendations` diz que o valor é o raio máximo e que lugar além dessa distância não entra. `ApiDocumentationValidatorTest` sozinho só exige `@Parameter` presente.

- [x] C11: ITs da issue contra Postgres real + Flyway (V46) com `NearbyV2PostgresSupport.register` + `recreateAndMigrate` / `IT_DATASOURCE_*`, `limitMaxBoundingBox=100` nos casos Porto Alegre, seeds V21/V22 intactos. H2, `RecommendedPlacesIntegrationTest` e Mockito sozinhos não fecham o critério. `./mvnw clean verify` verde com `IT_DATASOURCE_*`.
  - Prova: `./mvnw test -Dtest=RecommendedPlacesRadiusHttpPostgresTest && ./mvnw clean verify` com `IT_DATASOURCE_*`. A classe não usa o H2 de `src/test/resources/application.yaml`.

- [x] C12: Nenhuma migration V1–V46 editada. Sem V47. Sem comentário/javadoc de comportamento. Nenhum arquivo novo ou editado de produção passa de 1000 linhas. `GetRecommendedPlacesServiceTest` não ganha teste novo.
  - Prova: `git diff --name-only origin/develop...HEAD` sem `src/main/resources/db/migration/`; `wc -l` nos arquivos Java/SQL/YAML do Landing de produção `<= 1000`; `GetRecommendedPlacesServiceTest` sem método `@Test` novo em relação a `develop`

- [x] C13: #85, #86 e #87 ficam de fora desta implementação: latitude 123 continua o status HTTP vigente em `develop`; token inválido continua primeira página; `pageSize=0` e `range=-1` continuam o contrato HTTP vigente em `develop`.
  - Prova: `./mvnw test -Dtest=RecommendedPlacesRadiusHttpPostgresTest#siblingContractsUnchangedLatitude123InvalidTokenPageSizeZeroAndNegativeRange`. Nesta branch a partir de `6fcf079`, `pageSize=0` e `range=-1` ainda respondem 200 com padrão. Se a #87 já estiver em `develop`, o mesmo método afirma **400** e o rebase não restaura o 200.

- [x] C14: Compatível com #87 e #90. Esta branch não adiciona `@Min`/`@DecimalMin` nem a porta/probe da #90, salvo o que o rebase exigir para preservar o teto duro. Quem integrar por último em `develop` rebaseia o arquivo compartilhado.
  - Prova: inspeção do diff de `PlaceController.java` e `GetRecommendedPlacesService.java` contra `origin/develop`. Sem validação nova de `pageSize`/`range` mínimo. Sem porta nova de candidatos. Se `develop` já tiver a #90, o diff conserva a leitura sem foto e aplica o teto duro no raio efetivo, inclusive no probe vazio. Se `develop` já tiver a #87, o diff conserva `@Validated` / `@Min` / `@DecimalMin`.

## Lean-checks do plano

- Criteria 1–14 têm C1–C14.
- Decisões A–I estão em Problem, Flow, Impact, Surface, Landing, Criteria e Decisões acordadas.
- Produção Render usa `LIMIT_MAX_BOUNDING_BOX=100`. Os ITs de Porto Alegre ligam esse teto; com 50, C1 e C3 passam verdes no bug atual.
- Landing não cria migration. A leitura de candidatos fica no raio efetivo + haversine. Depois da #90, reusa a porta sem foto.
- Overlap #85/#86/#87/#90 registrado. O último a integrar em `develop` rebaseia. C13/C14 impedem fechar as irmãs neste branch e impedem desfazer o contrato delas no rebase.
- `GetRecommendedPlacesServiceTest` já passa de 1000 linhas: provas novas nascem em classes novas.
- ITs da issue usam Postgres + Flyway real. H2 e Mockito sozinhos não fecham C1–C4, C7 nem C11.
- Fixtures `RecommendedPlacesServiceFixture` e `RecommendedPlaceFixtures` entram no Landing: setup compartilhado pelos testes de recomendação, exigido pelo gate de duplicação.

## Handoff

- Plano: specs/93-recommendations-radius/plan.md
- Landing: `GetRecommendedPlacesService` (raio duro, sem expansão), OpenAPI de `range` em `PlaceController`, `GetRecommendedPlacesRadiusTest`, `RecommendedPlacesRadiusHttpPostgresTest`, `RecommendedPlacesServiceFixture`, `RecommendedPlaceFixtures`, `OpenApiDocsSmokeTest`, ajuste dos testes que exigiam expansão e dos setups que injetavam o incremento
- Fora de escopo: #85 #86 #87 #90 (exceto efeito colateral de uma query e o rebase), mudança de 404 vazio, SQL haversine novo, V47, nearby/discover/search, app mobile
- Verificador: `/speckit.verify` numa sessão que não implementou este código
- Implementação: `GetRecommendedPlacesService` aplica o raio duro; ITs Postgres C1–C14; sem `.dockerignore`
