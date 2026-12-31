# Validar pageSize e range em GET /v1/places/recommendations (Issue #87)

> Formato: `/speckit.lean-plan` (Problem · Flow · Impact · Relations · Surface · Landing · Criteria).
> Base: issue #87, QA de 31/12/2026 contra produção no Render, `develop` @ `6fcf079`.
> Branch: `fix/87-pagesize-range-validation`. Slug: `specs/87-pagesize-range-validation/`.
> Feedforward: Work Item `ISSUE-87` existe. Sessão anterior: lean-plan desta issue. Parent: nenhum. `.graphify/GRAPH_REPORT.md` ausente.
> Constituição em `.specify/memory/constitution.md` está no template vazio; os gates reais são `.cursor/rules/`.
> Irmãs #80–#99 correm em paralelo. #85, #86, #90 e #93 também tocam `GetRecommendedPlacesService`. Esta entrega fica na camada de request.

## Problem

Quem sofre: o app e qualquer cliente de `GET /api/registration/v1/places/recommendations`. Hoje `pageSize=0`, `pageSize=-5` e `range=-1` respondem **200** e o serviço troca o valor inválido pelo padrão.

Causa em `develop` @ `6fcf079`:

- `PlaceController.getRecommendedPlaces` encaminha `pageSize` e `range` sem Bean Validation.
- `GetRecommendedPlacesService` (paginado) só recusa `pageSize > MAX_PAGE_SIZE`. `pageSize` nulo ou `<= 0` vira `MAX_PLACE_SIZE_LIST`.
- O mesmo serviço usa `range` só quando `range >= 0`. Negativo cai em `INITIAL_DEFAULT_BOUNDING_BOX_RADIUS_KM`.

Verdade desejada: `pageSize` presente e menor que 1, e `range` presente e negativo, respondem **400**. Parâmetro omitido continua no padrão atual. `pageSize` acima do máximo e `range` acima do teto continuam **400** como hoje.

## Flow

1. Cliente chama `GET /api/registration/v1/places/recommendations` com `latitude` e `longitude` obrigatórios e, opcionalmente, `range`, `pageSize`, `nextPageToken`. Com `REQUIRE_API_TOKEN=true`, o filtro de API token segue **401** antes desta regra.
2. `latitude` ou `longitude` ausente continua **400** (`MissingServletRequestParameterException`). Formato não numérico continua **400** (`NumberFormatException`).
3. `pageSize` omitido continua `defaultValue = "5"`. `range` omitido continua `null` e o serviço aplica o raio padrão.
4. Com `@Validated` em `PlaceController`, `pageSize` presente passa por `@Min(value = 1, message = "{error.places.recommendation.page.size.invalid}")` e `range` presente passa por `@DecimalMin(value = "0", message = "{error.places.recommendation.range.invalid}")`. `null` em `range` permanece válido. `InternalizationConfig` já liga o `MessageSource` ao validator.
5. Violação vira `javax.validation.ConstraintViolationException`. `ExceptionHandlerAdvice` responde **400** com `DefaultResponse`, mensagem i18n já resolvida da restrição. O use case **não** é chamado. Sem `message = "{chave}"` nas anotações, o Bean Validation devolve o texto padrão em inglês e o critério 4 falha.
6. Valores válidos seguem o fluxo atual: `GetRecommendedPlacesUseCase` → `GetRecommendedPlacesService` → `PlaceRepository` → **200** com `NearbyPlacesResponse`, **404** se a primeira página vier vazia, **400** se `pageSize > maxPageSize` ou `range > limitMaxBoundingBox`.

## Impact

**Muda**

- `pageSize=0` e `pageSize` negativo em `/recommendations` passam de **200** com padrão para **400**.
- `range` negativo em `/recommendations` passa de **200** com raio padrão para **400**.
- OpenAPI do **400** de recomendações cita as novas chaves i18n.

**Não muda**

- `GetRecommendedPlacesService`, `GetRecommendedPlacesUseCase`, repositório, seed, ranking, expansão de raio, token de paginação.
- `pageSize` omitido (= 5), `range` omitido (raio padrão), `range=0`, `pageSize` de 1 até `maxPageSize`.
- **400** já existente para `pageSize` acima do máximo e `range` acima de 50 km.
- Nearby, search, discover, detalhes, login, schema. Nenhuma migration. V1–V46 intactas.
- Fallback silencioso do serviço quando alguém chama o use case direto com `pageSize <= 0` ou `range < 0`. O contrato HTTP deixa de alcançar esse fallback.

**Sobreposição com irmãs**

| Issue | Toque | Como esta entrega se isola |
| --- | --- | --- |
| #85 | lat/lon fora da faixa em `/recommendations`; sugere controller ou serviço | Esta issue não valida coordenadas. #85 pode reusar `@Validated` e o handler de `ConstraintViolationException`. Conflito possível nas anotações do mesmo método e em `ExceptionHandlerAdvice`. |
| #86 | `nextPageToken` inválido em `decodeOffset` | Fora deste Landing. Não alterar `GetRecommendedPlacesService`. |
| #90 | 404 lento e expansão de raio | Fora deste Landing. |
| #93 | resultado além do `range` pedido | Fora deste Landing. `range` válido continua com o comportamento atual de expansão. |
| #89 | 400 vs 422 em outras rotas | Recomendações já usam **400** + `DefaultResponse`. Esta issue não padroniza 422. |

Quem mergear depois rebaseia `PlaceController` e `ExceptionHandlerAdvice` se #85 tiver entrado.

## Relations

| Peça | Reuso vs criação |
| --- | --- |
| `PlaceController.getRecommendedPlaces` | **Editar** — `@Min` / `@DecimalMin` nos params já existentes, cada um com `message = "{chave i18n}"` |
| `PlaceController` | **Editar** — `@Validated` na classe |
| `ExceptionHandlerAdvice` | **Editar** — **400** `DefaultResponse` para `ConstraintViolationException` |
| `messages.properties` | **Editar** — duas chaves novas |
| Bean Validation (`spring-boot-starter-validation`) | **Reuso** — já no `pom.xml`; Boot 2.7.9 |
| `InternalizationConfig.validatorFactoryBean` | **Reuso** — `ValidationMessageSource` já aponta para `messages.properties` |
| `DefaultResponse` | **Reuso** — envelope **400** de recomendações |
| `PlacePageSizeExceededException` / `PlaceSearchRangeExceededException` | **Reuso** — tetos máximos intactos |
| `InvalidDiscoverRadiusException` | **Reuso de padrão** — **400** + chave i18n; não copiar a exceção |
| `GetRecommendedPlacesService` | **Intocado** |
| `RecommendedPlacesRequest` novo | **Não criar** — GET já usa `@RequestParam`; DTO extra aumenta o conflito com #85 |
| Flyway | **Nenhuma** migration |

Busca de reuso: não há `@Min` / `@DecimalMin` em controller. Discover recusa raio `<= 0` no serviço (`InvalidDiscoverRadiusException`). Esta issue não move a regra de recomendações para o serviço, para não disputar `GetRecommendedPlacesService` com #85/#86/#90/#93.

## Surface

Contexto: `/api/registration`.

**`GET /v1/places/recommendations`**

| Status | Quando |
| --- | --- |
| 200 | Coordenadas válidas e `pageSize`/`range` omitidos ou dentro da faixa. Corpo `NearbyPlacesResponse`. |
| 400 | `latitude`/`longitude` ausentes ou não numéricos; `pageSize < 1`; `range < 0`; `pageSize > maxPageSize`; `range` acima do teto. `DefaultResponse`. |
| 401 | API token ausente ou inválido, quando `REQUIRE_API_TOKEN=true`. |
| 404 | Primeira página sem recomendações (`error.places.recommendation.not.found`). |
| 500 | Falha inesperada. |

i18n novas:

- `error.places.recommendation.page.size.invalid` — `o tamanho da página deve ser no mínimo 1`
- `error.places.recommendation.range.invalid` — `o raio de busca não pode ser negativo`

i18n já existentes, intactas:

- `error.places.recommendation.page.size.exceeded`
- `error.places.recommendation.out.of.range`
- `error.places.recommendation.not.found`

OpenAPI: a descrição do **400** de `GET /v1/places/recommendations` passa a citar as duas chaves novas, além das atuais. `OpenApiDocsSmokeTest` acompanha.

## Landing

**application**

- `controller/PlaceController.java` — `@Validated`; `@Min(value = 1, message = "{error.places.recommendation.page.size.invalid}")` em `pageSize`; `@DecimalMin(value = "0", message = "{error.places.recommendation.range.invalid}")` em `range`; descrição OpenAPI do 400
- `advice/ExceptionHandlerAdvice.java` — handler **400** de `javax.validation.ConstraintViolationException`

**infrastructure**

- `resources/messages.properties` — duas chaves

**docs** (na implementação, não neste plano)

- `docs/changes/2026-12-31-recommendations-pagesize-range-validation.md`

**testes** (prova HTTP contra Postgres real + Flyway via `NearbyV2PostgresSupport` / `IT_DATASOURCE_*`; H2 e Mockito sozinhos não fecham a issue)

- `RecommendedPlacesQueryValidationHttpPostgresTest` — **criar**. `@SpringBootTest` + `@AutoConfigureMockMvc` + `@DynamicPropertySource` com `NearbyV2PostgresSupport.register(registry)` + `recreateAndMigrate()`. `src/test/resources/application.yaml` aponta para H2 com Flyway desligado; sem `register()`, a prova HTTP cai no H2 e o critério 6 falha. Coordenadas do seed Flyway V21 em Gramado (ex.: `-29.37855`, `-50.8744` ou as do QA `-29.3746`, `-50.8764`). Casos: `pageSize=0`, `pageSize=-5`, `range=-1` → **400**, `DefaultResponse.message` com o texto i18n resolvido e sem lista padrão; `pageSize` omitido, `pageSize=1`, `range=0`, `range` omitido → **200** com o seed V21; `pageSize=51` e `range=100` continuam **400** com as chaves atuais; use case não precisa ser mockado
- `PlaceControllerTest` — **não editar** (918 linhas; teto 1000)
- `GetRecommendedPlacesServiceTest` — **não editar** (já 1206 linhas; serviço intocado)
- `RecommendedPlacesIntegrationTest` — **não** é a prova desta issue (H2)
- `OpenApiDocsSmokeTest` — **Editar** — o 400 de recomendações passa a afirmar `error.places.recommendation.page.size.invalid` e `error.places.recommendation.range.invalid`, além das chaves atuais
- `./mvnw clean verify` verde com `IT_DATASOURCE_*`

**fora do Landing**

- `GetRecommendedPlacesService`, `GetRecommendedPlacesUseCase`, `GetRecommendedPlacesServiceTest`
- Validação de latitude/longitude (#85)
- Token de paginação inválido (#86)
- Expansão de raio e 404 lento (#90, #93)
- Migration Flyway, V1–V46
- Nearby, search, discover
- Comentário ou javadoc que explique comportamento
- Arquivo com mais de 1000 linhas
- Pull request, merge, comentário em issue

## Criteria

1. `GET /v1/places/recommendations` com `pageSize=0` ou `pageSize` negativo responde **400** e não devolve a lista padrão.
2. O mesmo GET com `range` negativo responde **400** e não aplica o raio padrão.
3. `pageSize` omitido, `pageSize=1`, `range` omitido e `range=0` continuam aceitos. `pageSize` acima do máximo e `range` acima do teto continuam **400** com as chaves atuais.
4. A recusa de mínimo usa as chaves `error.places.recommendation.page.size.invalid` e `error.places.recommendation.range.invalid` via `message = "{chave}"` nas anotações, envelope `DefaultResponse` com o texto resolvido.
5. `GetRecommendedPlacesService` permanece intocado. #85, #86, #90 e #93 não entram neste diff.
6. A prova HTTP roda contra Postgres migrado pelo Flyway (`NearbyV2PostgresSupport.register` + `recreateAndMigrate` / `IT_DATASOURCE_*`). H2, `RecommendedPlacesIntegrationTest` e Mockito sozinhos não fecham o critério.
7. OpenAPI do 400 de recomendações cita as duas chaves novas. `OpenApiDocsSmokeTest` afirma essas duas chaves.
8. Nenhuma migration V1–V46 é editada. Esta issue não adiciona migration.
9. Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas.
10. `./mvnw clean verify` verde com `IT_DATASOURCE_*`.

## Decisões acordadas

Marlon pediu execução autônoma. Cada item lista opções, a recomendação e a adoção.

### D1 — Onde validar

- A) Só na camada de request: `@Validated` + `@Min` / `@DecimalMin` em `PlaceController`.
- B) Só no `GetRecommendedPlacesService`, com exceções de domínio novas.
- C) Request e serviço, os dois recusando o valor.

**Recomendação: A.** O QA bate no HTTP. O serviço é o arquivo disputado por #85, #86, #90 e #93. **Adotada: A.**

### D2 — Forma da validação de request

- A) Anotações nos `@RequestParam` já existentes.
- B) DTO novo `RecommendedPlacesRequest` com `@Valid @ModelAttribute`.
- C) `if` manual no controller lançando exceção de domínio.

**Recomendação: A.** Menor diff, sem tipo novo, alinhado ao GET atual. C viola a convenção de Bean Validation. B facilita #85, mas aumenta o conflito no mesmo endpoint. **Adotada: A.**

### D3 — Status e envelope

- A) **400** + `DefaultResponse`, o contrato atual de recomendações.
- B) **422** + `StandardError`, o contrato de login/curadoria.
- C) **400** + `StandardError`.

**Recomendação: A.** A issue pede 400. Recomendações já devolvem `DefaultResponse` no 400. **Adotada: A.**

### D4 — Chaves i18n

- A) Chaves novas para mínimo de `pageSize` e `range` negativo.
- B) Reusar `page.size.exceeded` e `out.of.range`.
- C) Mensagem padrão do Bean Validation, sem i18n.

**Recomendação: A.** As chaves atuais falam de teto máximo. C viola a regra de i18n. As anotações levam `message = "{chave}"` para o `ValidationMessageSource` resolver o texto. **Adotada: A.**

### D5 — `range=0`

- A) Aceitar `range=0` (`range >= 0`, texto da issue).
- B) Exigir `range > 0`, como o raio do discover.

**Recomendação: A.** A issue só pede 400 para negativo. Hoje `range=0` já é usado como raio. **Adotada: A.**

### D6 — Teto máximo de `pageSize`

- A) Manter a checagem atual no serviço (`PlacePageSizeExceededException`).
- B) Mover o máximo para `@Max` no controller.

**Recomendação: A.** O máximo já responde 400 e lê `voy.services.places.maxPageSize`. `@Max(50)` fixo divergiria da config. **Adotada: A.**

### D7 — Handler de violação

- A) `ExceptionHandlerAdvice` mapeia `ConstraintViolationException` para **400** `DefaultResponse`.
- B) Deixar o 500 padrão do Boot 2.7.
- C) Handler genérico **400** `StandardError`.

**Recomendação: A.** Sem handler, `@Validated` em `@RequestParam` no Boot 2.7.9 tende a 500. O envelope precisa continuar `DefaultResponse`. O tipo é `javax.validation.ConstraintViolationException`. **Adotada: A.**

### D8 — Prova de regressão do serviço

- A) Não alterar testes do serviço; o fallback interno fica documentado como fora do contrato HTTP.
- B) Trocar o teste atual de `range=-30` e acrescentar casos no serviço.

**Recomendação: A.** Serviço intocado. `GetRecommendedPlacesServiceTest` já passa de 1000 linhas. **Adotada: A.**

## Fora de escopo

- #85 coordenadas, #86 token, #90/#93 raio e 404, #89/#88 status de outras rotas.
- Rejeitar `NaN` / infinito em `range` além do que `@DecimalMin` já fizer.
- Padronizar 422 em `/v1/places`.
- Pull request, merge, comentário em issue.

## Próximo passo

Implementação numa sessão nova: ler este plano e `checks.md`, aplicar o Landing, provar C1–C10. Depois, `/speckit.verify` numa sessão que não implementou este código.
