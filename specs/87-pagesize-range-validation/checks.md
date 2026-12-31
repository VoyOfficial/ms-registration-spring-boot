# Checks — Validar pageSize e range em GET /v1/places/recommendations

## Coverage

Um item por critério do plano. Nada do Criteria fica sem check. Nada entra aqui sem estar no Criteria.

- [ ] C1: `GET /v1/places/recommendations` com `pageSize=0` ou `pageSize` negativo responde **400** e não devolve a lista padrão.
  - Prova: `./mvnw test -Dtest=RecommendedPlacesQueryValidationHttpPostgresTest#pageSizeZeroReturns400,RecommendedPlacesQueryValidationHttpPostgresTest#pageSizeNegativeReturns400`

- [ ] C2: O mesmo GET com `range` negativo responde **400** e não aplica o raio padrão.
  - Prova: `./mvnw test -Dtest=RecommendedPlacesQueryValidationHttpPostgresTest#negativeRangeReturns400`

- [ ] C3: `pageSize` omitido, `pageSize=1`, `range` omitido e `range=0` continuam aceitos. `pageSize` acima do máximo e `range` acima do teto continuam **400** com as chaves atuais.
  - Prova: `./mvnw test -Dtest=RecommendedPlacesQueryValidationHttpPostgresTest#omittedPageSizeStillOk,RecommendedPlacesQueryValidationHttpPostgresTest#pageSizeOneStillOk,RecommendedPlacesQueryValidationHttpPostgresTest#omittedRangeStillOk,RecommendedPlacesQueryValidationHttpPostgresTest#zeroRangeStillOk,RecommendedPlacesQueryValidationHttpPostgresTest#pageSizeAboveMaxStill400,RecommendedPlacesQueryValidationHttpPostgresTest#rangeAboveMaxStill400`

- [ ] C4: A recusa de mínimo usa as chaves `error.places.recommendation.page.size.invalid` e `error.places.recommendation.range.invalid`, envelope `DefaultResponse`.
  - Prova: `./mvnw test -Dtest=RecommendedPlacesQueryValidationHttpPostgresTest#pageSizeZeroReturns400,RecommendedPlacesQueryValidationHttpPostgresTest#negativeRangeReturns400` (corpo contém a mensagem i18n resolvida e o campo `message` de `DefaultResponse`)

- [ ] C5: `GetRecommendedPlacesService` permanece intocado. #85, #86, #90 e #93 não entram neste diff.
  - Prova: `git diff --name-only origin/develop...HEAD` não lista `GetRecommendedPlacesService.java`, `GetRecommendedPlacesUseCase.java` nem `GetRecommendedPlacesServiceTest.java`

- [ ] C6: A prova HTTP roda contra Postgres migrado pelo Flyway (`NearbyV2PostgresSupport` / `IT_DATASOURCE_*`). H2, `RecommendedPlacesIntegrationTest` e Mockito sozinhos não fecham o critério.
  - Prova: `./mvnw test -Dtest=RecommendedPlacesQueryValidationHttpPostgresTest` com `IT_DATASOURCE_*`; a classe chama `NearbyV2PostgresSupport.recreateAndMigrate()`

- [ ] C7: OpenAPI do 400 de recomendações cita as duas chaves novas. `OpenApiDocsSmokeTest` cobre isso.
  - Prova: `./mvnw test -Dtest=OpenApiDocsSmokeTest`

- [ ] C8: Nenhuma migration V1–V46 é editada. Esta issue não adiciona migration.
  - Prova: `git diff --name-only origin/develop...HEAD -- src/main/resources/db/migration` vazio

- [ ] C9: Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas.
  - Prova: inspeção de `PlaceController.java`, `ExceptionHandlerAdvice.java` e `messages.properties`; `wc -l` em cada arquivo do Landing ≤ 1000

- [ ] C10: `./mvnw clean verify` verde com `IT_DATASOURCE_*`.
  - Prova: `./mvnw clean verify`

## Handoff

- Plano: specs/87-pagesize-range-validation/plan.md
- Landing: `PlaceController`, `ExceptionHandlerAdvice`, `messages.properties`, `RecommendedPlacesQueryValidationHttpPostgresTest`, `OpenApiDocsSmokeTest`
- Fora de escopo: `GetRecommendedPlacesService`, #85 coordenadas, #86 token, #90/#93 raio, migration, nearby/search/discover
- Verificador: `/speckit.verify` numa sessão que não implementou este código
