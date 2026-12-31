# Checks — Validar faixa de latitude e longitude em recomendações

## Coverage

Um item por critério do plano. Nada do Criteria fica sem check. Nada entra aqui sem estar no Criteria.

- [ ] C1: `GET /v1/places/recommendations?latitude=123&longitude=-50.8764` responde **400**, não **404**. O corpo é `DefaultResponse` e a mensagem cita latitude fora de [-90, 90].
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=RecommendedPlacesCoordinateValidationIT#latitude123Returns400Not404`

- [ ] C2: Latitude `< -90` ou `> 90` responde **400** com a mesma chave de latitude. Longitude `< -180` ou `> 180`, com latitude válida, responde **400** com a chave de longitude. Se as duas falham, a resposta usa a chave de latitude.
  - Prova: `./mvnw test -Dtest=RecommendedPlacesCoordinateValidatorTest#bothOutOfRangeReportsLatitudeFirst && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=RecommendedPlacesCoordinateValidationIT#outOfRangeLatitudeAndLongitudeReturn400`

- [ ] C3: Os limites `-90`, `90`, `-180` e `180` **não** disparam o 400 de faixa.
  - Prova: `./mvnw test -Dtest=RecommendedPlacesCoordinateValidatorTest#inclusiveBoundsAreAccepted && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=RecommendedPlacesCoordinateValidationIT#inclusiveBoundsAreNotRange400`

- [ ] C4: `NaN`, `Infinity` e `-Infinity` em latitude ou longitude respondem **400** de faixa, não 404 e não 500.
  - Prova: `./mvnw test -Dtest=RecommendedPlacesCoordinateValidatorTest#nanAndInfinityAreRejected && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=RecommendedPlacesCoordinateValidationIT#nanAndInfinityReturnRange400`

- [ ] C5: Latitude/longitude não numérica continua **400** `formato errado`. Parâmetro ausente continua **400** de parâmetro obrigatório. API token ausente continua **401** quando o filtro está ligado, inclusive se a coordenada estiver fora da faixa.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=RecommendedPlacesCoordinateValidationIT#nonNumericAndMissingKeepCurrentStatus,RecommendedPlacesCoordinateApiTokenIT#missingApiTokenReturns401BeforeRangeCheck`

- [ ] C6: Coordenada na faixa em Gramado, no Postgres migrado pelo Flyway (seed V21+V22), responde **200** com lista. `(0, 0)` não é 400 de faixa e permanece **404** `não encontrado` quando não há recomendação.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=RecommendedPlacesCoordinateValidationIT#inRangeGramadoReturns200AndZeroZeroStays404`

- [ ] C7: A validação ocorre no controller/request. `GetRecommendedPlacesUseCase` não é chamado quando a faixa falha. `GetRecommendedPlacesService` permanece intocado.
  - Prova: `./mvnw test -Dtest=RecommendedPlacesCoordinateControllerTest#outOfRangeDoesNotCallUseCase`; `git diff --name-only origin/develop...HEAD` sem `GetRecommendedPlacesService.java`

- [ ] C8: OpenAPI do 400 de recommendations declara `DefaultResponse`, cita as chaves de faixa e mantém `missing`, `error.places.recommendation.out.of.range` e `error.places.recommendation.page.size.exceeded`. Nearby, search e discover não mudam de contrato nesta entrega.
  - Prova: `./mvnw test -Dtest=OpenApiDocsSmokeTest`; `git diff --name-only origin/develop...HEAD` sem mudança de contrato em nearby/search/discover

- [ ] C9: Nenhuma migration nova. V1–V46 intactas. ITs da issue contra Postgres real migrado pelo Flyway. `./mvnw clean verify` verde.
  - Prova: `git diff --name-only origin/develop...HEAD` sem `db/migration`; `./mvnw clean verify` com `IT_DATASOURCE_*`

- [ ] C10: Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas. `GetRecommendedPlacesServiceTest`, `PlaceControllerTest`, `DiscoverPlacesControllerTest` e `DiscoverPlacesWebSlice` não são editados.
  - Prova: inspeção dos arquivos do Landing; `wc -l` em cada arquivo Java/SQL/YAML tocado ≤ 1000; `git diff --name-only origin/develop...HEAD` sem `GetRecommendedPlacesServiceTest.java`, `PlaceControllerTest.java`, `DiscoverPlacesControllerTest.java` e `DiscoverPlacesWebSlice.java`

## Lean-checks do plano

- Criteria 1–10 têm C1–C10.
- Decisões A–J estão fechadas no Problem, Flow, Impact, Surface, Landing, Criteria e na seção Decisões acordadas.
- Não há lista "Decisões em aberto".
- A isola o service por causa das irmãs #86/#87/#90/#93.
- J impede `@Component` no validador: `DiscoverPlacesWebSlice` só importa `PlaceController` e `ExceptionHandlerAdvice`.
- Flow e C5 preservam o 400 atual de formato: corpo `formato errado`. `ExceptionHandlerAdvice` fica intocado.
- C4 cobre `NaN`, `Infinity` e `-Infinity` nos dois eixos.
- C6 exige **200** em Gramado no Postgres Flyway; `(0, 0)` continua 404 de ausência.
- C8 mantém os tokens já exigidos pelo smoke de OpenAPI e acrescenta as chaves novas.
- Landing cita Postgres Flyway, advice próprio, nenhuma `V47`, IT de API token e arquivos já acima ou perto de 1000 linhas que não entram no diff.
- Gates do projeto no plano: Postgres real + Flyway, `./mvnw clean verify`, sem comentário/javadoc de comportamento, teto de 1000 linhas.

## Handoff

- Plano: specs/85-latitude-validation/plan.md
- Landing: `PlaceController.getRecommendedPlaces`, `RecommendedPlacesCoordinateValidator`, `InvalidRecommendationCoordinateException`, `InvalidRecommendationCoordinateAdvice`, `messages.properties`, `OpenApiDocsSmokeTest`, `RecommendedPlacesCoordinateValidatorTest`, `RecommendedPlacesCoordinateValidationIT`, `RecommendedPlacesCoordinateApiTokenIT`, `RecommendedPlacesCoordinateControllerTest`, `docs/changes/2026-12-31-recommendation-coordinate-range.md`
- Fora de escopo: service de recomendações, nearby/search/discover, irmãs #80–#84 e #86–#99, migration `V47`, `ExceptionHandlerAdvice`, `DiscoverPlacesWebSlice`, `PlaceControllerTest`
- Overlap: `PlaceController.java` (#84 details; #87 se validar no controller); `OpenApiDocsSmokeTest`; `V47` reservado de fato para #91/#96
- Verificador: `/speckit.verify` numa sessão que não implementou este código
- Implementação: sessão seguinte; esta sessão só fecha o plano e os checks
