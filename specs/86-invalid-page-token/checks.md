# Checks — Token de paginação inválido em recomendações e busca

## Coverage

Um item por critério do plano. Nada do Criteria fica sem check. Nada entra aqui sem estar no Criteria.

- [x] C1: `GET /v1/places/recommendations` com `nextPageToken=invalido` responde **400** e `DefaultResponse.message` igual a `The pagination token is invalid or expired. Start again without nextPageToken.` Não devolve a primeira página.
  - Prova: `./mvnw test-compile failsafe:integration-test failsafe:verify -Dit.test=InvalidPageTokenHttpPostgresIT#recommendationsInvalidTokenReturns400`

- [x] C2: `POST /v1/places/search` com query `nextPageToken` inválido responde o mesmo **400** e a mesma mensagem. Não devolve a primeira página.
  - Prova: `./mvnw test-compile failsafe:integration-test failsafe:verify -Dit.test=InvalidPageTokenHttpPostgresIT#searchInvalidTokenReturns400`

- [x] C3: Token malformado, Base64 sem HMAC e HMAC adulterado são inválidos nas duas rotas.
  - Prova: `./mvnw test -Dtest=GetRecommendedPlacesInvalidPageTokenTest,SearchPlacesServiceTest#mustRejectInvalidPaginationToken && ./mvnw test-compile failsafe:integration-test failsafe:verify -Dit.test=InvalidPageTokenHttpPostgresIT#malformedUnsignedAndTamperedTokensReturn400`

- [x] C4: Token omitido, vazio ou em branco (`isBlank()`, inclusive `" "`) continua a primeira página nas duas rotas (200/404/204 conforme o resultado atual).
  - Prova: `./mvnw test -Dtest=GetRecommendedPlacesInvalidPageTokenTest,SearchPlacesServiceTest && ./mvnw test-compile failsafe:integration-test failsafe:verify -Dit.test=InvalidPageTokenHttpPostgresIT#blankOrMissingTokenKeepsFirstPage`

- [x] C5: Token HMAC válido emitido pela primeira página continua a segunda página nas duas rotas.
  - Prova: `./mvnw test -Dtest=GetRecommendedPlacesServiceTest#testGetRecommendedPlacesWithPaginationShouldNavigateThroughMultiplePages,SearchPlacesServiceTest#mustPaginateAcrossPagesWithToken && ./mvnw test-compile failsafe:integration-test failsafe:verify -Dit.test=InvalidPageTokenHttpPostgresIT#validHmacTokenReturnsSecondPage`

- [x] C6: Token inválido em recomendações não consulta `PlaceRepository`. Token inválido na busca não chama `GooglePlacesPort.textSearch` nem `PlaceRepository`.
  - Prova: `./mvnw test -Dtest=GetRecommendedPlacesInvalidPageTokenTest,SearchPlacesServiceTest#mustRejectInvalidPaginationToken && ./mvnw test-compile failsafe:integration-test failsafe:verify -Dit.test=InvalidPageTokenHttpPostgresIT#searchInvalidTokenReturns400`

- [x] C7: Nearby com token inválido continua **400**. Discover com token inválido continua **422**.
  - Prova: `./mvnw test -Dtest=InvalidPaginationTokenAdviceTest && ./mvnw test-compile failsafe:integration-test failsafe:verify -Dit.test=InvalidPageTokenHttpPostgresIT#nearbyStays400AndDiscoverStays422`

- [x] C8: OpenAPI de recomendações e de busca declara **400** com `error.places.pagination.token.invalid`. O 400 de recomendações conserva `missing`, `error.places.recommendation.out.of.range` e `error.places.recommendation.page.size.exceeded`.
  - Prova: `./mvnw test -Dtest=OpenApiDocsSmokeTest`

- [x] C9: A prova HTTP da issue roda contra Postgres migrado pelo Flyway (`IT_DATASOURCE_*`). H2 e Mockito sozinhos não fecham o critério.
  - Prova: `./mvnw test-compile failsafe:integration-test failsafe:verify -Dit.test=InvalidPageTokenHttpPostgresIT`

- [x] C10: Nenhuma migration V1–V46 é editada. Esta issue não adiciona `V47`.
  - Prova: `git diff --name-only origin/develop...HEAD -- src/main/resources/db/migration` vazio

- [x] C11: O diff de produção fica em `decodeOffset`, `decodePagination` e nas descrições OpenAPI 400. Raio, `pageSize`, `range`, ranking, seed, ordem da busca e fotos ficam como em `6fcf079`.
  - Prova: `git diff origin/develop...HEAD -- src/main/java` restrito a `GetRecommendedPlacesService.java`, `SearchPlacesService.java` e `PlaceController.java`; inspeção de que `findActiveRecommendedPlaces`, ranking, seed, ordenação da busca e fotos não mudam

- [x] C12: Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas, salvo `GetRecommendedPlacesServiceTest`, que já tem 1206 e só troca o corpo do teste de token inválido.
  - Prova: inspeção dos arquivos do Landing; `wc -l` em cada arquivo Java/SQL/YAML tocado; `GetRecommendedPlacesServiceTest` sem métodos novos

- [x] C13: `./mvnw clean verify` verde com `IT_DATASOURCE_*`.
  - Prova: `./mvnw clean verify`

- [x] C14: Gate 2 Places: live IT verde porque o diff de produção inclui `SearchPlacesService`.
  - Prova: `RUN_PLACES_LIVE_IT=true ./scripts/run-places-live-it.sh`

## Handoff

- Plano: specs/86-invalid-page-token/plan.md
- Landing: `GetRecommendedPlacesService.decodeOffset`, `SearchPlacesService.decodePagination`, OpenAPI 400 em `PlaceController`, `GetRecommendedPlacesInvalidPageTokenTest`, `GetRecommendedPlacesServiceTest`, `SearchPlacesServiceTest`, `InvalidPaginationTokenAdviceTest`, `InvalidPageTokenHttpPostgresIT` em `br.voy.application.controller`, `OpenApiDocsSmokeTest`
- Fora de escopo: nearby/discover, vínculo/expiração do token, `nextPageToken` no JSON da busca, irmãs #85/#87/#90/#92/#93/#94, migration, PR
- Decisões adotadas: A 400 nearby; B query param; C só falha do encoder; D blank/`isBlank()` = primeira página; E classes novas + IT Postgres; F sem V47
- Verificador: `/speckit.verify` numa sessão que não implementou este código
- Implementação: sessão seguinte; esta sessão só fecha o plano e os checks
