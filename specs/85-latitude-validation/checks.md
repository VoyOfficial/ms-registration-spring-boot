# Checks — Validar faixa de latitude e longitude em recomendações

## Coverage

Um item por critério do plano. Nada do Criteria fica sem check. Nada entra aqui sem estar no Criteria.

- [ ] C1: `GET /v1/places/recommendations?latitude=123&longitude=-50.8764` responde **400**, não **404**. O corpo é `DefaultResponse` e a mensagem cita latitude fora de [-90, 90].
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=RecommendedPlacesCoordinateValidationIT#latitude123Returns400Not404`

- [ ] C2: Latitude `< -90` ou `> 90` responde **400** com a mesma chave de latitude. Longitude `< -180` ou `> 180`, com latitude válida, responde **400** com a chave de longitude.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=RecommendedPlacesCoordinateValidationIT#outOfRangeLatitudeAndLongitudeReturn400`

- [ ] C3: Os limites `-90`, `90`, `-180` e `180` **não** disparam o 400 de faixa.
  - Prova: `./mvnw test -Dtest=RecommendedPlacesCoordinateValidatorTest && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=RecommendedPlacesCoordinateValidationIT#inclusiveBoundsAreNotRange400`

- [ ] C4: `NaN` e infinito em latitude ou longitude respondem **400** de faixa, não 404 e não 500.
  - Prova: `./mvnw test -Dtest=RecommendedPlacesCoordinateValidatorTest#nanAndInfinityAreRejected && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=RecommendedPlacesCoordinateValidationIT#nanLatitudeReturns400`

- [ ] C5: Latitude/longitude não numérica continua **400** de formato. Parâmetro ausente continua **400** de parâmetro obrigatório. API token ausente continua **401** quando o filtro está ligado.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=RecommendedPlacesCoordinateValidationIT#nonNumericMissingAndApiTokenKeepCurrentStatus`

- [ ] C6: Coordenada na faixa em Gramado preserva o contrato atual de recomendações (200 com lista, ou 404 se não houver). `(0, 0)` não é 400 de faixa.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=RecommendedPlacesCoordinateValidationIT#inRangeGramadoKeepsCurrentContractAndZeroZeroIsNotRange400`

- [ ] C7: A validação ocorre no controller/request. `GetRecommendedPlacesUseCase` não é chamado quando a faixa falha. `GetRecommendedPlacesService` permanece intocado.
  - Prova: `./mvnw test -Dtest=RecommendedPlacesCoordinateControllerTest#outOfRangeDoesNotCallUseCase`; `git diff --name-only origin/develop...HEAD` sem `GetRecommendedPlacesService.java`

- [ ] C8: OpenAPI do 400 de recommendations declara `DefaultResponse` e cita as chaves de faixa. Nearby, search e discover não mudam de contrato nesta entrega.
  - Prova: `./mvnw test -Dtest=OpenApiDocsSmokeTest`; `git diff --name-only origin/develop...HEAD` sem mudança de contrato em nearby/search/discover

- [ ] C9: Nenhuma migration nova. V1–V46 intactas. ITs da issue contra Postgres real migrado pelo Flyway. `./mvnw clean verify` verde.
  - Prova: `git diff --name-only origin/develop...HEAD` sem `db/migration`; `./mvnw clean verify` com `IT_DATASOURCE_*`

- [ ] C10: Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas. `GetRecommendedPlacesServiceTest` e `PlaceControllerTest` não são editados.
  - Prova: inspeção dos arquivos do Landing; `wc -l` em cada arquivo Java/SQL/YAML tocado ≤ 1000; `git diff --name-only origin/develop...HEAD` sem `GetRecommendedPlacesServiceTest.java` e sem `PlaceControllerTest.java`

## Lean-checks do plano

- Criteria 1–10 têm C1–C10.
- Decisões A–I estão fechadas no Problem, Flow, Impact, Surface, Landing, Criteria e na seção Decisões acordadas.
- Não há lista "Decisões em aberto".
- A isola o service por causa das irmãs #86/#87/#90/#93.
- Landing cita Postgres Flyway, advice próprio, nenhuma `V47` e arquivos já acima ou perto de 1000 linhas que não entram no diff.
- Gates do projeto no plano: Postgres real + Flyway, `./mvnw clean verify`, sem comentário/javadoc de comportamento, teto de 1000 linhas.

## Handoff

- Plano: specs/85-latitude-validation/plan.md
- Landing: `PlaceController.getRecommendedPlaces`, `RecommendedPlacesCoordinateValidator`, `InvalidRecommendationCoordinateException`, `InvalidRecommendationCoordinateAdvice`, `messages.properties`, `OpenApiDocsSmokeTest`, `RecommendedPlacesCoordinateValidationIT`
- Fora de escopo: service de recomendações, nearby/search/discover, irmãs #80–#84 e #86–#99, migration `V47`, `ExceptionHandlerAdvice`
- Overlap: `PlaceController.java` (#84 details; #87 se validar no controller); `OpenApiDocsSmokeTest`; `V47` reservado de fato para #91/#96
- Verificador: `/speckit.verify` numa sessão que não implementou este código
- Implementação: sessão seguinte; esta sessão só fecha o plano e os checks
