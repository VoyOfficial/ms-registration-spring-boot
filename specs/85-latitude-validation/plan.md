# Validar faixa de latitude e longitude em recomendações (Issue #85)

> Formato: `/speckit.lean-plan` (Problem · Flow · Impact · Relations · Surface · Landing · Criteria).
> Base: issue #85, QA de 31/12/2026 contra produção no Render, `develop` @`6fcf079`. Sem comentários na issue. Sem parent.
> Branch: `fix/85-latitude-validation`. Slug: `specs/85-latitude-validation/`.
> Feedforward: Work Item `ISSUE-85`. Sessão de plano: `2026-12-31-issue-85-latitude-validation-lean-plan`. Parent: nenhum. `.graphify/GRAPH_REPORT.md` ausente.
> Irmãs do mesmo QA (#80–#99) correm em paralelo. #86, #87, #90 e #93 tocam `GetRecommendedPlacesService`. Esta mudança fica no controller/request e **não** edita esse service.
> Lean-checks independentes em 31/12/2026 conferiram o plano contra a issue, o código e o HTTP atual.

## Problem

Quem sofre: o app e qualquer cliente de `GET /api/registration/v1/places/recommendations`. Hoje `latitude=123&longitude=-50.8764` é um `Double` válido para o binder, o `PlaceController` repassa ao use case, `GetRecommendedPlacesService.findActiveRecommendedPlaces` (linhas 127–166) monta o bounding box com a coordenada fora da faixa, a busca não acha lugar e o fluxo termina em `RecommendedPlacesNotFoundException` → **404** `não encontrado`. Latitude não numérica já devolve **400** com `DefaultResponse` e mensagem `formato errado`. `NaN`, `Infinity` e `-Infinity` também passam no binder e hoje caem no mesmo **404**. A faixa geográfica não é checada.

Verdade desejada: latitude fora de **[-90, 90]** ou longitude fora de **[-180, 180]** em `GET /v1/places/recommendations` responde **400** com `DefaultResponse` e mensagem da faixa, no mesmo envelope dos outros 400 dessa rota. Coordenada dentro da faixa segue o contrato atual (200, 404 de ausência, 400 de `range`/`pageSize` já existentes). Os limites inclusivos `-90`, `90`, `-180` e `180` continuam aceitos.

## Flow

1. Cliente chama `GET /api/registration/v1/places/recommendations?latitude=&longitude=` (e `range` / `pageSize` / `nextPageToken` opcionais). Com `REQUIRE_API_TOKEN=true`, o filtro de API token continua **401** antes de qualquer validação de coordenada.
2. Parâmetro ausente continua **400** (`MissingServletRequestParameterException`). Valor não numérico continua **400** `formato errado` (`NumberFormatException` no advice atual; o `case` de recommendations não casa com o path depois do `substring(17)`, então vale o default). Esta entrega **não** corrige essa mensagem e **não** edita `ExceptionHandlerAdvice`.
3. `PlaceController.getRecommendedPlaces` entrega `latitude` e `longitude` a `RecommendedPlacesCoordinateValidator` **antes** de chamar `GetRecommendedPlacesUseCase`.
4. O validador recusa `null` residual, `NaN`, infinito, latitude `< -90` ou `> 90`, longitude `< -180` ou `> 180`. Limites inclusivos passam. `(0, 0)` passa: é coordenada geográfica válida; ausência de recomendação nesse ponto continua **404**.
5. Latitude inválida lança `InvalidRecommendationCoordinateException` com chave `error.places.recommendation.latitude.out.of.range`. Longitude inválida usa `error.places.recommendation.longitude.out.of.range`. Se as duas falham, a latitude é reportada primeiro.
6. `InvalidRecommendationCoordinateAdvice` (advice próprio, no padrão de `InvalidPaginationTokenAdvice`) mapeia a exception para **400** e `DefaultResponse` com a mensagem i18n. O use case **não** é chamado.
7. Coordenada válida segue o fluxo atual: controller → `GetRecommendedPlacesUseCase` → service → repositório → 200 / 404 / 400 de raio ou `pageSize` já existentes.

## Impact

**Muda**

- `GET /v1/places/recommendations` recusa latitude/longitude fora da faixa com **400**, em vez de seguir a busca e cair em **404**.
- OpenAPI do 400 dessa rota passa a citar a faixa de latitude e de longitude, sem apagar os tokens já exigidos pelo smoke (`missing`, `error.places.recommendation.out.of.range`, `error.places.recommendation.page.size.exceeded`).
- Duas chaves i18n novas em `messages.properties`.

**Não muda**

- `GetRecommendedPlacesService`, `GetRecommendedPlacesUseCase`, `decodeOffset`, expansão de raio, seed, ranking, paginação.
- 200, 404 `não encontrado`, 400 de parâmetro ausente, 400 `formato errado`, 400 de `range` acima do teto, 400 de `pageSize` acima do teto.
- Nearby (`GET /v1/places`), search, discover, details, registry.
- Schema: nenhuma migration. V1–V46 intactas. Esta entrega **não** cria `V47`.
- Token de API, JWT, `isSaved`.
- `ExceptionHandlerAdvice`, `DiscoverPlacesWebSlice`, `DiscoverPlacesControllerTest`, `PlaceControllerTest`.

**Sobreposição com irmãs (não implementar aqui)**

| Issue | Toque | Como esta branch se isola |
| --- | --- | --- |
| #86 token de página inválido | `GetRecommendedPlacesService.decodeOffset` | Service intocado |
| #87 `pageSize`/`range` | `GetRecommendedPlacesService` linhas 86–91, 99, 130 | Service intocado; #87 pode também mexer no mesmo método do controller — conflito possível só em `PlaceController.getRecommendedPlaces` |
| #90 404 lento em São Paulo | expansão de raio no service | Service intocado |
| #93 raio além do `range` | `findActiveRecommendedPlaces` | Service intocado |
| #84 details | `PlaceController.getPlaceDetails` | Método de recomendações só; details intocado |
| #89 / #88 | `ExceptionHandlerAdvice` | Advice novo; `ExceptionHandlerAdvice` intocado |
| #91 / #96 | pedem `V47` | Esta branch não cria migration |
| #98 fotos | resposta de recomendações | Contrato de lista intocado |

`PlaceController.java` (528 linhas) e `OpenApiDocsSmokeTest` são o overlap residual de arquivo com qualquer irmã que edite o mesmo controller ou o smoke de OpenAPI.

## Relations

| Peça | Reuso vs criação |
| --- | --- |
| `PlaceController.getRecommendedPlaces` | **Editar** — chama o validador antes do use case |
| `GetRecommendedPlacesService` / `GetRecommendedPlacesUseCase` | **Intocado** |
| `Coordinates` | **Intocado** — nearby/search/discover constroem esse tipo; validar no construtor mudaria três contratos fora da #85 |
| `HardExclusionPolicy.hasValidCoordinates` | **Não reusar** — faixa igual, mas também exclui `(0, 0)` e `NaN` de **lugar persistido**, não de query HTTP |
| `FileOpenDataAdapter.usableCoordinates` | **Não reusar** — ingestão, mesma exclusão de `(0, 0)` |
| `RecommendedPlacesCoordinateValidator` | **Criar** em `application.controller` — faixa da query de recomendações; **sem** estereótipo Spring |
| `InvalidRecommendationCoordinateException` | **Criar** em `domain.exception` — chave i18n, sem Spring Web |
| `InvalidRecommendationCoordinateAdvice` | **Criar** em `application.advice` — 400 + `DefaultResponse`, no padrão de `InvalidPaginationTokenAdvice` |
| `ExceptionHandlerAdvice` | **Intocado** |
| `DiscoverPlacesWebSlice` | **Intocado** — o slice só importa `PlaceController` e `ExceptionHandlerAdvice`; um `@Component` novo no controller quebraria `DiscoverPlacesControllerTest` |
| `messages.properties` | **Editar** — duas chaves |
| Flyway | **Nenhuma** migration |

Busca de reuso: não há `@DecimalMin`/`@DecimalMax` nem validador de faixa de query de places. O 400 de formato já existe no advice (`formato errado`). `InvalidDiscoverRadiusException` é o precedente de 400 + i18n + `DefaultResponse` para query inválida. Bean Validation em `Request` mudaria o 400 para `StandardError` e o smoke de OpenAPI.

## Surface

Contexto: `/api/registration`.

**`GET /v1/places/recommendations`**

| Status | Quando | Corpo |
| --- | --- | --- |
| 200 | Coordenada na faixa e há recomendações (ou página seguinte vazia com token) | `NearbyPlacesResponse` como hoje |
| 400 | Latitude ausente, não numérica, ou fora de [-90, 90] | Ausente: `MissingServletRequestParameterException`, como hoje. Formato: `formato errado`, como hoje. Fora da faixa: `DefaultResponse`, `error.places.recommendation.latitude.out.of.range` |
| 400 | Longitude fora de [-180, 180] (latitude válida) | `DefaultResponse`, `error.places.recommendation.longitude.out.of.range` |
| 400 | `range` / `pageSize` já recusados hoje | Sem mudança |
| 401 | API token ausente/inválido quando `REQUIRE_API_TOKEN=true` | Como hoje; a faixa não é avaliada |
| 404 | Coordenada na faixa e nenhuma recomendação | `não encontrado`, como hoje |

i18n novo:

- `error.places.recommendation.latitude.out.of.range` — `latitude fora do intervalo [-90, 90]`
- `error.places.recommendation.longitude.out.of.range` — `longitude fora do intervalo [-180, 180]`

OpenAPI: a descrição do 400 de `getRecommendedPlaces` passa a citar as duas chaves novas e **mantém** `missing`, `error.places.recommendation.out.of.range` e `error.places.recommendation.page.size.exceeded`. `OpenApiDocsSmokeTest` continua exigindo `DefaultResponse` no 400 e esses três tokens, e passa a exigir as chaves novas. Schema do 400 permanece `DefaultResponse` (não `StandardError` de Bean Validation).

## Landing

Só o que a implementação cria ou edita. Sem código de produção neste passo.

**application**

- `controller/PlaceController.java` — em `getRecommendedPlaces`, validar latitude/longitude antes do use case. Instanciar `RecommendedPlacesCoordinateValidator` no próprio controller (`new` em campo final), sem `@Autowired` de bean novo. Não alterar nearby, search, discover, details, registry.
- `controller/RecommendedPlacesCoordinateValidator.java` — faixa inclusiva, rejeita `NaN` e infinito. Sem `@Component`.
- `advice/InvalidRecommendationCoordinateAdvice.java` — 400 + `DefaultResponse` + i18n.

**domain**

- `exception/InvalidRecommendationCoordinateException.java` — carrega a chave i18n (`latitude` ou `longitude`).

**infrastructure**

- `resources/messages.properties` — as duas chaves.
- Flyway: nenhum arquivo. Não criar `V47`. Não editar V1–V46.

**docs**

- `docs/changes/2026-12-31-recommendation-coordinate-range.md` — contrato HTTP da #85 (`.cursor/rules/documentation.mdc`).

**testes** (prova da issue contra Postgres real + Flyway via `NearbyV2PostgresSupport` / `IT_DATASOURCE_*`; H2, repositório em memória e Mockito sozinhos **não** fecham o critério)

- `RecommendedPlacesCoordinateValidatorTest` — limites inclusivos `-90`/`90`/`-180`/`180`; `123`; `-90.0001`; `90.0001`; `180.0001`; `-180.0001`; `NaN`; `Infinity`; `-Infinity`; `(0, 0)` aceito; as duas fora da faixa reportam latitude primeiro.
- `RecommendedPlacesCoordinateValidationIT` — `@SpringBootTest` + MockMvc + `NearbyV2PostgresSupport.register` / `recreateAndMigrate`. Use case real, sem mock do service. Casos:
  - `latitude=123&longitude=-50.8764` do QA → 400, `DefaultResponse`, mensagem `latitude fora do intervalo [-90, 90]`, **não** 404
  - `latitude=-90.0001` e `latitude=90.0001` → 400 da chave de latitude
  - `longitude=181` e `longitude=-181` com latitude válida → 400 da chave de longitude
  - `latitude=123&longitude=181` → 400 da chave de latitude
  - `latitude=-90`, `90`, `longitude=-180` e `180` **não** são 400 de faixa
  - `latitude=NaN`, `Infinity`, `-Infinity` e longitude `NaN`/`Infinity` → 400 de faixa, não 404 e não 500
  - Gramado (`RecommendedPlacesTestData.GRAMADO_LATITUDE` / `GRAMADO_LONGITUDE`) após Flyway V21+V22 → **200** com lista não vazia
  - `(0, 0)` → **404** `não encontrado`, não 400 de faixa
  - `latitude=abc` → 400 `formato errado`
  - latitude ausente → 400 de parâmetro obrigatório
- `RecommendedPlacesCoordinateApiTokenIT` — `@SpringBootTest` com `voy.security.require-api-token=true` e Postgres Flyway: `GET` de recommendations sem `Authorization`, inclusive com `latitude=123`, responde **401**; a faixa não vira 400.
- `RecommendedPlacesCoordinateControllerTest` — `@SpringBootTest` + MockMvc com `GetRecommendedPlacesUseCase` mockado: 400 de faixa **não** chama o use case. Arquivo novo: `PlaceControllerTest` já tem 918 linhas.
- `OpenApiDocsSmokeTest` — 400 de recommendations cita as chaves novas, continua `DefaultResponse` e continua contendo `missing`, `error.places.recommendation.out.of.range` e `error.places.recommendation.page.size.exceeded`.
- `RecommendedPlacesIntegrationTest`, `PlaceControllerTest`, `DiscoverPlacesControllerTest`, `DiscoverPlacesWebSlice`, `GetRecommendedPlacesServiceTest` (já com 1206 linhas) **não** são editados.
- `./mvnw clean verify` verde com `IT_DATASOURCE_*`.

**fora do Landing**

- `GetRecommendedPlacesService.java` e `GetRecommendedPlacesServiceTest.java`
- `ExceptionHandlerAdvice.java`
- `Coordinates.java`, nearby, search, discover
- `DiscoverPlacesWebSlice.java`, `DiscoverPlacesControllerTest.java`, `PlaceControllerTest.java`
- Qualquer `V47__*.sql` e edição de V1–V46
- Comentário ou javadoc que explique comportamento
- Arquivo com mais de 1000 linhas
- Correções das irmãs #80–#84 e #86–#99
- Correção da mensagem `formato errado` / do `substring(17)` em `ExceptionHandlerAdvice`

## Criteria

1. `GET /v1/places/recommendations?latitude=123&longitude=-50.8764` responde **400**, não **404**. O corpo é `DefaultResponse` e a mensagem cita latitude fora de [-90, 90].
2. Latitude `< -90` ou `> 90` responde **400** com a mesma chave de latitude. Longitude `< -180` ou `> 180`, com latitude válida, responde **400** com a chave de longitude. Se as duas falham, a resposta usa a chave de latitude.
3. Os limites `-90`, `90`, `-180` e `180` **não** disparam o 400 de faixa.
4. `NaN`, `Infinity` e `-Infinity` em latitude ou longitude respondem **400** de faixa, não 404 e não 500.
5. Latitude/longitude não numérica continua **400** `formato errado`. Parâmetro ausente continua **400** de parâmetro obrigatório. API token ausente continua **401** quando o filtro está ligado, inclusive se a coordenada estiver fora da faixa.
6. Coordenada na faixa em Gramado, no Postgres migrado pelo Flyway (seed V21+V22), responde **200** com lista. `(0, 0)` não é 400 de faixa e permanece **404** `não encontrado` quando não há recomendação.
7. A validação ocorre no controller/request. `GetRecommendedPlacesUseCase` não é chamado quando a faixa falha. `GetRecommendedPlacesService` permanece intocado.
8. OpenAPI do 400 de recommendations declara `DefaultResponse`, cita as chaves de faixa e mantém `missing`, `error.places.recommendation.out.of.range` e `error.places.recommendation.page.size.exceeded`. Nearby, search e discover não mudam de contrato nesta entrega.
9. Nenhuma migration nova. V1–V46 intactas. ITs da issue contra Postgres real migrado pelo Flyway. `./mvnw clean verify` verde.
10. Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas. `GetRecommendedPlacesServiceTest`, `PlaceControllerTest`, `DiscoverPlacesControllerTest` e `DiscoverPlacesWebSlice` não são editados.

## Decisões acordadas

Marlon pediu execução autônoma. Cada item abaixo lista as opções, a recomendação adotada e o motivo. Criteria 1–10 assumem estes valores.

### A. Onde validar

1. Controller/request (`PlaceController` + `RecommendedPlacesCoordinateValidator`), service intocado.
2. `GetRecommendedPlacesService`, como a issue aponta nas linhas 127–166.
3. Construtor de `Coordinates`, valendo para nearby, search, discover e recommendations.

**Adotada: 1.** Isola o merge das irmãs #86/#87/#90/#93 no service. A opção 3 mudaria três contratos fora da #85 e colidiria com #80/#82.

### B. Status e envelope

1. **400** + `DefaultResponse`, igual ao 400 de formato/ausência/raio/`pageSize` desta rota. A issue pede 400.
2. **422** + `StandardError`, padrão de login/signup.
3. **400** + `StandardError` de Bean Validation (`MethodArgumentNotValidException`).

**Adotada: 1.** Mantém o smoke de OpenAPI (`DefaultResponse` no 400) e o pedido da issue.

### C. Escopo de rotas

1. Só `GET /v1/places/recommendations`.
2. Também nearby, search e discover.
3. Recommendations e nearby.

**Adotada: 1.** A #85 reproduz só recommendations. Estender agora amplia overlap com #80/#82 e foge do bug reproduzido.

### D. Longitude, NaN e infinito

1. Validar latitude **e** longitude; `NaN`, `Infinity` e `-Infinity` contam como fora da faixa.
2. Só latitude, como o título da issue.
3. Latitude e longitude; `NaN` segue o binder e pode virar 500.

**Adotada: 1.** A sugestão da issue pede as duas faixas. `NaN`/`Infinity`/`-Infinity` são `Double` aceitos pelo binder e hoje também caem na busca com **404**.

### E. Mensagem e i18n

1. Duas chaves; texto em português alinhado aos 400 já existentes desta rota (`não encontrado`, `raio de busca máxima...`). Se as duas falham, reportar latitude primeiro.
2. Uma mensagem combinada para o par.
3. Reusar a mensagem atual de formato (`formato errado`).

**Adotada: 1.** A issue pede mensagem de latitude fora de [-90, 90]. Chaves distintas evitam misturar formato e faixa. A mensagem de formato permanece `formato errado`; esta entrega não reabre `ExceptionHandlerAdvice`.

### F. Advice

1. Advice novo `InvalidRecommendationCoordinateAdvice`, no padrão de `InvalidPaginationTokenAdvice`.
2. Handler novo em `ExceptionHandlerAdvice`.
3. `ResponseStatusException` no controller, mensagem já resolvida.

**Adotada: 1.** #89 mexe em `ExceptionHandlerAdvice`. Advice próprio reduz conflito. i18n continua no advice, não no controller.

### G. `(0, 0)` e reuso de `HardExclusionPolicy`

1. `(0, 0)` é faixa válida; 404 se não houver recomendação. Não reusar `HardExclusionPolicy`.
2. Recusar `(0, 0)` como coordenada inválida.
3. Reusar `HardExclusionPolicy.hasValidCoordinates` na query.

**Adotada: 1.** `(0, 0)` está dentro de [-90, 90] e [-180, 180]. A exclusão de `(0, 0)` vale para lugar persistido, não para a query do usuário. `RecommendedPlacesIntegrationTest` já usa `(0, 0)` para o 404 de ausência.

### H. Migration

1. Nenhuma. V1–V46 intactas. Não criar `V47`.
2. Check constraint no banco via `V47`.
3. Esperar #91/#96 e reusar o número livre.

**Adotada: 1.** O bug é de contrato HTTP. Check constraint não devolve 400. #91 e #96 já pedem `V47` para schema.

### I. Prova

1. IT HTTP contra Postgres Flyway (`NearbyV2PostgresSupport`) + unidade do validador + MockMvc que o use case não é chamado + IT de API token.
2. Só `@WebMvcTest` / H2 / Mockito.
3. Só `RecommendedPlacesIntegrationTest` em H2.

**Adotada: 1.** A restrição desta rodada exige Postgres real migrado. Mockito/H2 sozinhos não fecham a issue. Gramado no Postgres migrado já devolve 200 em `NearbyV2SeedHttpPostgresTest`; o IT da #85 exige o mesmo 200, não “200 ou 404”.

### J. Injeção do validador

1. Classe concreta sem `@Component`, instanciada no `PlaceController`. `DiscoverPlacesWebSlice` permanece intocado.
2. `@Component` + `@Autowired` no controller, e editar `DiscoverPlacesWebSlice` para importar o bean.
3. `@WebMvcTest` novo e editar `PlaceControllerTest`.

**Adotada: 1.** `DiscoverPlacesControllerTest` sobe `PlaceController` só com `ExceptionHandlerAdvice`. Um bean obrigatório novo derruba o slice e o `./mvnw clean verify`. `PlaceControllerTest` já tem 918 linhas e fica fora do diff.

## Fora de escopo

- Implementar neste passo; `/speckit.tasks`; `/speckit.implement`.
- Validar faixa em nearby, search ou discover.
- #86 token inválido, #87 `pageSize`/`range`, #90 404 lento, #93 raio além do `range`.
- Qualquer outra irmã #80–#84, #88–#92, #94–#99.
- Corrigir a mensagem de formato ou o recorte de path em `ExceptionHandlerAdvice`.
- Pull request, merge, comentário em issue.

## Próximo passo

Implementação numa sessão seguinte, seguindo este plano e `specs/85-latitude-validation/checks.md`. Sem pull request.
