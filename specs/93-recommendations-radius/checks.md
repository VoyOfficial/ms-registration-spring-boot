# Checks — Raio das recomendações respeita o `range` pedido

## Coverage

Um item por critério do plano. Nada do Criteria fica sem check. Nada entra aqui sem estar no Criteria.

- [ ] C1: `GET /v1/places/recommendations?latitude=-30.0410&longitude=-51.2229&range=50` no schema Flyway com os seeds V21/V22 **não** devolve nenhum dos 11 patrocinados de Gramado/Canela. Com seed desligada a primeira página é **404**.
  - Prova: `./mvnw test -Dtest=RecommendedPlacesRadiusHttpPostgresTest#portoAlegreRange50DoesNotReturnGramadoSeeds`

- [ ] C2: Toda recomendação devolvida tem distância haversine `<=` raio efetivo. `range=50` nunca inclui lugar a 79 km. Canto do bounding box além do raio sai pelo haversine.
  - Prova: `./mvnw test -Dtest=GetRecommendedPlacesRadiusTest#haversineDropsPlaceBeyondRequestedRange,GetRecommendedPlacesRadiusTest#boundingBoxCornerBeyondRangeIsDropped && ./mvnw test -Dtest=RecommendedPlacesRadiusHttpPostgresTest#gramadoRange10KeepsEveryDistanceWithinTenKm`

- [ ] C3: Sem `range`, o raio efetivo é 10 km e também é teto duro. Porto Alegre sem `range` não recebe Gramado.
  - Prova: `./mvnw test -Dtest=RecommendedPlacesRadiusHttpPostgresTest#portoAlegreDefaultRangeDoesNotReturnGramadoSeeds`

- [ ] C4: Em Gramado/Canela, o default 10 km continua **200** com patrocinados ativos locais (seeds dentro de ~10 km do ponto de teste). Ranking e paginação permanecem.
  - Prova: `./mvnw test -Dtest=RecommendedPlacesRadiusHttpPostgresTest#gramadoDefaultRangeStillReturnsLocalSponsoredPlaces && ./mvnw test -Dtest=RecommendedPlacesIntegrationTest`

- [ ] C5: `findActiveRecommendedPlaces` faz uma única `findPlacesWithinBoundingBox` por request de busca (sem loop +5 km até o teto).
  - Prova: `./mvnw test -Dtest=GetRecommendedPlacesRadiusTest#searchUsesSingleBoundingBoxQuery`

- [ ] C6: `range` acima de `limitMaxBoundingBox` continua **400**. O teto de produção (100) e o default yaml (50) não mudam de valor.
  - Prova: `./mvnw test -Dtest=GetRecommendedPlacesServiceTest#testGetRecommendedPlacesThrowsExceptionWhenRadiusExceedsLimit,RecommendedPlacesIntegrationTest#shouldReturn400WhenSearchRangeExceedsMaximum` e inspeção de `application.yaml` (`limitMaxBoundingBox` default 50) e `render.yaml` (`LIMIT_MAX_BOUNDING_BOX` 100)

- [ ] C7: Lista vazia na primeira página continua **404** `error.places.recommendation.not.found`. Página além do fim continua **200** vazia.
  - Prova: `./mvnw test -Dtest=RecommendedPlacesRadiusHttpPostgresTest#portoAlegreRange50DoesNotReturnGramadoSeeds,RecommendedPlacesIntegrationTest#shouldReturn404WhenNoRecommendedPlacesExistForCoordinates,RecommendedPlacesIntegrationTest#shouldReturn200WithEmptyPlacesWhenPaginationIsPastLastPage`

- [ ] C8: Seed V2.1, quando ligada, usa o mesmo raio efetivo do pedido; lugar com score alto fora do raio continua de fora. Com seed desligada, orgânico não entra.
  - Prova: `./mvnw test -Dtest=NearbyV2SeedHttpPostgresTest,SponsoredOnlyRecommendationTest,RecommendationSeedPolicyTest`

- [ ] C9: Exclusões duras, janela de recomendação e `status` continuam valendo. Contrato #67 Criteria 13 intacto.
  - Prova: `./mvnw test -Dtest=HardExclusionListsTest,GetRecommendedPlacesDefaultWindowTest,SponsoredOnlyRecommendationTest,RecommendedPlacesIntegrationTest#shouldExcludeExpiredHardRockCafeFromRecommendations`

- [ ] C10: OpenAPI de `range` descreve teto duro. `ApiDocumentationValidatorTest` verde.
  - Prova: `./mvnw test -Dtest=ApiDocumentationValidatorTest,ArchitectureFitnessTest`

- [ ] C11: ITs da issue contra Postgres real + Flyway (V46), sem H2 e sem Mockito como única prova. `./mvnw clean verify` verde.
  - Prova: `./mvnw test -Dtest=RecommendedPlacesRadiusHttpPostgresTest && ./mvnw clean verify`

- [ ] C12: Nenhuma migration V1–V46 editada. Sem V47. Sem comentário/javadoc de comportamento. Nenhum arquivo novo ou editado de produção passa de 1000 linhas. `GetRecommendedPlacesServiceTest` não ganha teste novo.
  - Prova: `git diff --name-only origin/develop...HEAD` sem `src/main/resources/db/migration/`; `wc -l` nos arquivos Java/SQL/YAML do Landing de produção `<= 1000`; `GetRecommendedPlacesServiceTest` sem método `@Test` novo em relação a `develop`

- [ ] C13: #85, #86 e #87 ficam de fora: latitude 123 continua o status atual; token inválido continua primeira página; `pageSize=0` e `range=-1` continuam o comportamento atual.
  - Prova: `./mvnw test -Dtest=RecommendedPlacesRadiusHttpPostgresTest#siblingContractsUnchangedLatitude123InvalidTokenPageSizeZeroAndNegativeRange`

## Lean-checks do plano

- Criteria 1–13 têm C1–C13.
- Decisões A–H estão em Problem, Flow, Impact, Surface, Landing, Criteria e Decisões acordadas.
- Produção Render usa `LIMIT_MAX_BOUNDING_BOX=100`; o IT da QA liga esse teto para a expansão antiga falhar o check.
- Landing não cria migration. Query continua `findPlacesWithinBoundingBox` + haversine no raio efetivo.
- Overlap #85/#86/#87/#90 registrado; C13 impede fechar essas issues neste branch.
- `GetRecommendedPlacesServiceTest` já passa de 1000 linhas: provas novas nascem em classes novas.

## Handoff

- Plano: specs/93-recommendations-radius/plan.md
- Landing: `GetRecommendedPlacesService` (raio duro, sem expansão), OpenAPI de `range` em `PlaceController`, `GetRecommendedPlacesRadiusTest`, `RecommendedPlacesRadiusHttpPostgresTest`, ajuste dos testes que exigiam expansão
- Fora de escopo: #85 #86 #87 #90 (exceto efeito colateral de uma query), mudança de 404 vazio, SQL haversine novo, V47, nearby/discover/search, app mobile
- Verificador: `/speckit.verify` numa sessão que não implementou este código
- Implementação: sessão seguinte; este branch de plano só contém `specs/93-recommendations-radius/`
