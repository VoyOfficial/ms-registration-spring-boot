# Checks — Validar pageSize e range em GET /v1/places/recommendations

## Coverage

Um item por critério do plano. Nada do Criteria fica sem check. Nada entra aqui sem estar no Criteria.

- [x] C1: `GET /v1/places/recommendations` com `pageSize=0` ou `pageSize` negativo responde **400** e não devolve a lista padrão.
  - Prova: `./mvnw test -Dtest=RecommendedPlacesQueryValidationHttpPostgresTest#pageSizeZeroReturns400,RecommendedPlacesQueryValidationHttpPostgresTest#pageSizeNegativeReturns400` (status **400**, corpo `DefaultResponse` sem `places`)

- [x] C2: O mesmo GET com `range` negativo responde **400** e não aplica o raio padrão.
  - Prova: `./mvnw test -Dtest=RecommendedPlacesQueryValidationHttpPostgresTest#negativeRangeReturns400` (status **400**, corpo `DefaultResponse` sem `places`)

- [x] C3: `pageSize` omitido, `pageSize=1`, `range` omitido e `range=0` continuam aceitos. `pageSize` acima do máximo e `range` acima do teto continuam **400** com as chaves atuais.
  - Prova: `./mvnw test -Dtest=RecommendedPlacesQueryValidationHttpPostgresTest#omittedPageSizeStillOk,RecommendedPlacesQueryValidationHttpPostgresTest#pageSizeOneStillOk,RecommendedPlacesQueryValidationHttpPostgresTest#omittedRangeStillOk,RecommendedPlacesQueryValidationHttpPostgresTest#zeroRangeStillOk,RecommendedPlacesQueryValidationHttpPostgresTest#pageSizeAboveMaxStill400,RecommendedPlacesQueryValidationHttpPostgresTest#rangeAboveMaxStill400` (os dois últimos afirmam `o tamanho máximo da página é` e `raio de busca máxima é de`)

- [x] C4: A recusa de mínimo usa as chaves `error.places.recommendation.page.size.invalid` e `error.places.recommendation.range.invalid` via `message = "{chave}"` nas anotações, envelope `DefaultResponse` com o texto resolvido.
  - Prova: `./mvnw test -Dtest=RecommendedPlacesQueryValidationHttpPostgresTest#pageSizeZeroReturns400,RecommendedPlacesQueryValidationHttpPostgresTest#negativeRangeReturns400` (corpo contém `o tamanho da página deve ser no mínimo 1` ou `o raio de busca não pode ser negativo` no campo `message` de `DefaultResponse`)

- [x] C5: `GetRecommendedPlacesService` permanece intocado. #85, #86, #90 e #93 não entram neste diff.
  - Prova: `git diff --name-only origin/develop...HEAD` não lista `GetRecommendedPlacesService.java`, `GetRecommendedPlacesUseCase.java` nem `GetRecommendedPlacesServiceTest.java`; o diff de `PlaceController.java` não acrescenta validação de latitude/longitude nem muda `nextPageToken`

- [x] C6: A prova HTTP roda contra Postgres migrado pelo Flyway (`NearbyV2PostgresSupport.register` + `recreateAndMigrate` / `IT_DATASOURCE_*`). H2, `RecommendedPlacesIntegrationTest` e Mockito sozinhos não fecham o critério.
  - Prova: `./mvnw test -Dtest=RecommendedPlacesQueryValidationHttpPostgresTest` com `IT_DATASOURCE_*`; a classe chama `NearbyV2PostgresSupport.register` em `@DynamicPropertySource` e `recreateAndMigrate()`; o datasource efetivo não é o H2 de `src/test/resources/application.yaml`

- [x] C7: OpenAPI do 400 de recomendações cita as duas chaves novas. `OpenApiDocsSmokeTest` afirma essas duas chaves.
  - Prova: `./mvnw test -Dtest=OpenApiDocsSmokeTest` (a descrição do 400 de `/v1/places/recommendations` contém `error.places.recommendation.page.size.invalid` e `error.places.recommendation.range.invalid`)

- [x] C8: Nenhuma migration V1–V46 é editada. Esta issue não adiciona migration.
  - Prova: `git diff --name-only origin/develop...HEAD -- src/main/resources/db/migration` vazio

- [x] C9: Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas.
  - Prova: inspeção de `PlaceController.java`, `ExceptionHandlerAdvice.java` e `messages.properties`; `wc -l` ≤ 1000 em `PlaceController.java`, `ExceptionHandlerAdvice.java`, `messages.properties`, `RecommendedPlacesQueryValidationHttpPostgresTest.java` e `OpenApiDocsSmokeTest.java`

- [x] C10: `./mvnw clean verify` verde com `IT_DATASOURCE_*`.
  - Prova: `./mvnw clean verify` com `IT_DATASOURCE_*` definidas

## Handoff

- Plano: specs/87-pagesize-range-validation/plan.md
- Landing: `PlaceController`, `ExceptionHandlerAdvice`, `messages.properties`, `RecommendedPlacesQueryValidationHttpPostgresTest`, `OpenApiDocsSmokeTest`
- Fora de escopo: `GetRecommendedPlacesService`, #85 coordenadas, #86 token, #90/#93 raio, migration, nearby/search/discover
- Verificador: `/speckit.verify` numa sessão que não implementou este código
