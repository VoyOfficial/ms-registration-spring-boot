# Token de paginação inválido em recomendações e busca (Issue #86)

> Formato: `/speckit.lean-plan` (Problem · Flow · Impact · Relations · Surface · Landing · Criteria).
> Base: issue #86, QA de 31/12/2026 contra produção no Render, `develop` @ `6fcf079`. Sem comentários na issue. Sem parent.
> Branch: `fix/86-invalid-page-token`. Slug: `specs/86-invalid-page-token/plan.md`.
> Feedforward desta revisão: Work Item `ISSUE-86` existe. Sessão anterior: lean-plan. Parent: nenhum. `.graphify/GRAPH_REPORT.md` ausente.
> Constituição em `.specify/memory/constitution.md` está no template vazio; os gates reais são `.cursor/rules/`.
> Irmãs #80–#99 correm em paralelo. #85, #87, #90 e #93 também tocam `GetRecommendedPlacesService`. #94 toca a paginação de `SearchPlacesService`. #92 também toca a busca (fotos). Este plano só troca o decode do token. Não valida coordenada, `pageSize`, `range`, raio, ranking, ordem global da página 2, nem download de foto.
> Lean-checks independente em `e987dad`: o diagnóstico do bug confere com o código em `6fcf079`. Os ajustes abaixo fecham lacunas de Landing e de prova. Sem código de produção nesta revisão.

## Problem

Quem sofre: o app e qualquer cliente que pagina `GET /v1/places/recommendations` ou `POST /v1/places/search`. Hoje um `nextPageToken` inválido (`invalido`, Base64 sem HMAC, checksum adulterado) é engolido e a API devolve **200** com a **primeira página**. O nearby já responde **400** e o discover **422** no mesmo caso.

Causa no código em `6fcf079`:

- `GetRecommendedPlacesService.decodeOffset` (linhas 236–241) captura `IllegalArgumentException` e devolve offset `0`.
- `SearchPlacesService.decodePagination` (linhas 241–251) captura o erro, loga `Invalid token, treating as first page` e devolve offset `0`.

`PaginationTokenEncoder.decode` já rejeita token malformado, formato desconhecido e checksum inválido com `IllegalArgumentException`. O encoder trata só nulo ou `isEmpty()` como offset `0`. Espaço em branco (`" "`) hoje cai no `catch` e também vira primeira página. Nearby (`readState`) e discover tratam `isBlank()` como primeira página.

Verdade desejada: token presente e inválido em recomendações ou busca lança `InvalidPaginationTokenException`. `InvalidPaginationTokenAdvice` responde **400** com `DefaultResponse` e a chave `error.places.pagination.token.invalid`, igual ao nearby. A primeira página só sai quando o token está ausente, vazio ou em branco (`isBlank()`). Token HMAC válido continua paginando.

## Flow

1. Cliente chama `GET /api/registration/v1/places/recommendations?latitude=&longitude=&nextPageToken=` ou `POST /api/registration/v1/places/search?place=&latitude=&longitude=&nextPageToken=` com corpo opcional `{ "types", "ordination" }`. Com `REQUIRE_API_TOKEN=true`, o filtro de API token continua **401** antes do decode.
2. `PlaceController` repassa o `nextPageToken` da query. Default atual: string vazia quando o parâmetro falta. Corpo da busca continua só `types` e `ordination`.
3. `GetRecommendedPlacesService.getRecommendedPlaces(..., nextPageToken)`:
   - Token nulo, vazio ou em branco (`isBlank()`): offset `0`, fluxo atual. Não chama o encoder.
   - Token presente e não blank: `PaginationTokenEncoder.decode`. `IllegalArgumentException` vira `InvalidPaginationTokenException` (`malformed` ou a mensagem do encoder). Sem consulta ao repositório.
   - Token válido: offset do encoder. Offset maior que o total continua **200** com lista vazia, como o teste atual de offset `10000`.
4. `SearchPlacesService.searchPlaces(..., nextPageToken)`:
   - Token nulo, vazio ou em branco (`isBlank()`): estado inicial (`offset 0`, conjunto vazio, Google token nulo). Hoje o decode usa `isEmpty()`, então `" "` ia ao encoder.
   - Token presente e inválido: `InvalidPaginationTokenException`. Sem busca no banco e sem `GooglePlacesPort.textSearch`.
   - Token válido: offset, `shownPlaceIds` e token Google seguem o fluxo atual. A ordem entre páginas (#94) não muda neste trabalho.
5. `InvalidPaginationTokenAdvice` já mapeia a exception para **400**, corpo `DefaultResponse` com `error.places.pagination.token.invalid` (`The pagination token is invalid or expired. Start again without nextPageToken.`). O `reason` interno vai só para o log `Invalid pagination token: {}`.
6. Nearby (`GET /v1/places`) permanece **400**. Discover (`GET /v1/places/discover`) permanece **422**.

## Impact

**Muda**

- Recomendações e busca recusam `nextPageToken` presente e inválido com **400**, em vez de **200** com a primeira página.
- Os dois services deixam de engolir `IllegalArgumentException` do encoder.
- OpenAPI das duas rotas passa a citar **400** de token inválido.
- Testes que hoje esperam primeira página com token inválido passam a esperar a exception / o **400**.

**Não muda**

- Token omitido, vazio ou em branco (`isBlank()`): primeira página, igual ao nearby e ao discover.
- Token HMAC válido: paginação atual de recomendações e de busca, inclusive lista vazia quando o offset passa do total (recomendações) ou a continuação não tem itens (busca).
- Formato do token de recomendações e de busca: continua o encoder offset + HMAC. Sem vínculo com latitude/longitude/termo, sem expiração, sem snapshot. Nearby (#68) e discover ficam no formato deles.
- Nearby **400**, discover **422**, chave i18n já existente, `PAGINATION_SECRET_KEY`.
- Validação de coordenada (#85), `pageSize`/`range` (#87), 404 lento em São Paulo (#90), raio além do `range` (#93), ordem da página 2 da busca (#94), fotos da busca (#92).
- Schema: nenhuma migration. V1–V46 intactas. Sem `V47`.
- App mobile, login, nearby V2, discover snapshot.

**Sobreposição com irmãs**

- `#85`, `#87`, `#90`, `#93`: mesmo `GetRecommendedPlacesService`. Esta branch só edita `decodeOffset` (e o `throw` correspondente). Não mexe em `findActiveRecommendedPlaces`, `pageSize`, `range` nem expansão de raio.
- `#94`: mesmo `SearchPlacesService` e o mesmo `decodePagination`. Esta branch só troca o decode (blank/`isBlank()` e o `catch` que hoje devolve a primeira página). Não reordena página 2 nem altera o cursor.
- `#92`: busca e fotos. Fora deste Landing.
- Quem integrar depois faz merge de `develop` e resolve conflito só nesses métodos de decode, se outra irmã já tiver entrado.

## Relations

| Peça | Reuso vs criação |
| --- | --- |
| `InvalidPaginationTokenException` | **Reuso** — mesma exception do nearby |
| `InvalidPaginationTokenAdvice` | **Reuso** — já devolve 400 + `DefaultResponse` |
| `error.places.pagination.token.invalid` | **Reuso** — `messages.properties` linha 30 |
| `PaginationTokenEncoder.decode` | **Reuso** — continua lançando `IllegalArgumentException`; os services traduzem |
| `GetRecommendedPlacesService.decodeOffset` | **Editar** — relançar em vez de offset 0 |
| `SearchPlacesService.decodePagination` | **Editar** — relançar em vez de primeira página |
| `PlaceController` OpenAPI 400 | **Editar** — descrever token inválido nas duas rotas |
| `GetRecommendedPlacesUseCase` / `SearchPlacesUseCase` | **Reuso** — assinatura intacta |
| `NearbyPaginationToken` / `DiscoverPaginationToken` | **Intocado** |
| `InvalidDiscoverPaginationTokenException` / handler 422 | **Intocado** |
| `SearchPlacesRequest` | **Intocado** — sem campo `nextPageToken` |
| Flyway | **Nenhuma** migration |
| Tipo novo de UseCase, Service, Validator, encoder ou advice | **Não criar** |

Busca de reuso: o contrato de recusa já existe no nearby (`GetNearbyPlacesService.readState` + `InvalidPaginationTokenAdvice`). Discover usa outra exception e 422. Recomendações e busca já compartilham o encoder; falta só deixar a falha subir.

## Surface

Contexto: `/api/registration`.

**`GET /v1/places/recommendations`**

| Status | Quando | Corpo |
| --- | --- | --- |
| 200 | Token omitido, vazio, em branco (`isBlank()`), ou HMAC válido | `NearbyPlacesResponse` (`places`, `nextPageToken`, alias `nextTokenPage`) |
| 400 | `nextPageToken` presente e inválido | `DefaultResponse`, `message` = `The pagination token is invalid or expired. Start again without nextPageToken.` |
| 400 | `pageSize` acima do máximo, `range` acima do limite (já hoje) | `DefaultResponse` atual |
| 404 | Sem recomendações na primeira página (já hoje) | `DefaultResponse` |

**`POST /v1/places/search`**

Query: `place`, `latitude`, `longitude`, `nextPageToken` opcional. Body: `{ "types", "ordination" }`.

| Status | Quando | Corpo |
| --- | --- | --- |
| 200 | Página com itens, ou continuação vazia com token válido | `NearbyPlacesResponse` |
| 204 | Primeira busca sem itens (já hoje) | vazio |
| 400 | Query obrigatória ausente (já hoje) | validação atual |
| 400 | `nextPageToken` de query presente e inválido | mesmo `DefaultResponse` do nearby |
| 403 / 422 / 429 | Erros Google já mapeados | intactos |

`nextPageToken` no JSON do body continua ignorado: o contrato OpenAPI lê o parâmetro de query. A issue cita “corpo”; o controller e o smoke OpenAPI usam query. O QA reproduz com `?nextPageToken=invalido`.

i18n: reutilizar `error.places.pagination.token.invalid`. Sem chave nova.

OpenAPI: o 400 de recomendações já existe para parâmetro ausente, range e pageSize; a descrição **acrescenta** `error.places.pagination.token.invalid` e conserva `missing`, `error.places.recommendation.out.of.range` e `error.places.recommendation.page.size.exceeded` (`OpenApiDocsSmokeTest` já exige esses três). O 400 da busca acrescenta a mesma chave à descrição atual de query params obrigatórios. Schema do 400: `DefaultResponse`, como o nearby.

## Landing

Só o que a implementação cria ou edita. Sem código de produção neste passo de plano.

**domain**

- `service/GetRecommendedPlacesService.java` — `decodeOffset`: token nulo/vazio/em branco (`isBlank()`) → `0` sem chamar o encoder; falha do encoder → `InvalidPaginationTokenException`. Sem mudança em raio, ranking, seed ou `pageSize`.
- `service/SearchPlacesService.java` — `decodePagination`: token nulo/vazio/em branco (`isBlank()`) → estado inicial; falha do encoder → `InvalidPaginationTokenException`. Trocar o `isEmpty()` atual por `isBlank()`. Remover o log `treating as first page`. Sem mudança na montagem da página, persistência Google ou ordenação.

**application**

- `controller/PlaceController.java` — OpenAPI 400 das duas rotas cita o token inválido. Sem lógica nova no controller: a advice já cobre a exception.

**infrastructure**

- Nenhuma classe nova. Encoder, advice, `messages.properties` e Flyway intactos.

**docs** (na implementação, não neste commit de plano)

- `docs/changes/2026-12-31-invalid-page-token.md` — contrato HTTP de recomendações e busca (`.cursor/rules/documentation.mdc`).

**testes** (prova HTTP contra Postgres real + Flyway via `PostgresItSupport` / `IT_DATASOURCE_*`; H2, repositório em memória e Mockito sozinhos **não** fecham a issue)

- `GetRecommendedPlacesInvalidPageTokenTest` (**criar**) — unidade: `invalido`/`invalid-token`, Base64 sem HMAC e checksum adulterado lançam `InvalidPaginationTokenException` e **não** chamam `PlaceRepository`. Token nulo, vazio, em branco (`" "`) e HMAC válido seguem o fluxo atual. Classe nova porque `GetRecommendedPlacesServiceTest` já tem **1206** linhas (teto 1000).
- `GetRecommendedPlacesServiceTest.testGetRecommendedPlacesWithPaginationShouldHandleInvalidToken` — **substituir** a expectativa de primeira página por `assertThrows`, sem acrescentar métodos (arquivo já acima de 1000).
- `SearchPlacesServiceTest` (431 linhas) — **substituir** `mustTreatInvalidTokenAsFirstPage` por `mustRejectInvalidPaginationToken`: `invalido`, Base64 sem HMAC e checksum adulterado lançam `InvalidPaginationTokenException`; `googlePlacesPort.textSearch` e `placeRepository` não são chamados. Token nulo, vazio e `" "` continuam primeira página. HMAC válido (`mustPaginateAcrossPagesWithToken`) permanece.
- `InvalidPaginationTokenAdviceTest` — **editar**: 400 também em `GET /v1/places/recommendations` e `POST /v1/places/search` quando o use case lança a exception. Nearby continua 400. MockMvc usa `/v1/places/...` (sem context-path), como o teste atual.
- `InvalidPageTokenHttpPostgresIT` (**criar**, Failsafe, pacote `br.voy.application.controller`) — `PostgresItSupport` é package-private nesse pacote. `@SpringBootTest` + `PostgresItSupport` + Flyway até V46 + `IT_DATASOURCE_*`. `@MockBean GooglePlacesPort` devolve lista vazia. Seed Flyway V21/V22 basta para recomendações em Gramado (`pageSize` default 5, 11 lugares). A busca usa `nearbyPageSize` 20 e `findByNameContainingIgnoreCase`; o seed sozinho **não** emite `nextPageToken` na primeira página. Inserir pelo menos 21 lugares ativos com o mesmo fragmento de nome, dentro de 5 km, para a busca paginar. Métodos:
  - `recommendationsInvalidTokenReturns400` — `GET /v1/places/recommendations?...&nextPageToken=invalido` → 400 e a mensagem i18n, sem lista.
  - `searchInvalidTokenReturns400` — `POST /v1/places/search?place=&latitude=&longitude=&nextPageToken=invalido` → 400, `GooglePlacesPort.textSearch` com zero interações.
  - `malformedUnsignedAndTamperedTokensReturn400` — as três formas inválidas nas duas rotas → 400.
  - `blankOrMissingTokenKeepsFirstPage` — token omitido, `nextPageToken=` e `nextPageToken=%20` nas duas rotas continuam o status atual (200/404/204 conforme o seed).
  - `validHmacTokenReturnsSecondPage` — token HMAC da primeira página continua 200 na segunda, nas duas rotas.
  - `nearbyStays400AndDiscoverStays422` — nearby `not-a-token` continua 400; discover `not-a-token` continua 422.
- `OpenApiDocsSmokeTest` — 400 de recomendações e de busca citam `error.places.pagination.token.invalid`. O 400 de recomendações continua citando `missing`, `error.places.recommendation.out.of.range` e `error.places.recommendation.page.size.exceeded`.
- `PlaceControllerTest` (918 linhas) e `PlaceSearchControllerTest` (H2) **não** recebem o caso novo: o teto de 1000 e a regra de Postgres real ficam no IT.
- `./mvnw clean verify` verde com `IT_DATASOURCE_*`. Sem essas variáveis as ITs Failsafe falham.
- Gate 2 Places: a busca muda de comportamento no decode. A implementação roda o live IT de Places (`PlacesApiClientIT` / `./scripts/run-places-live-it.sh`) porque o DoD exige Google real quando search entra no diff. O token inválido em si não precisa de Google: o IT Postgres afirma zero chamadas ao port.

**fora do Landing**

- `GetNearbyPlacesService`, `DiscoverPlacesService`, `NearbyPaginationToken`, `DiscoverPaginationToken`, `PaginationTokenEncoder`
- Validação de #85/#87, performance/404 de #90, raio de #93, ordem de #94, fotos de #92
- `SearchPlacesRequest` com `nextPageToken` no body
- Migration `V47` ou edição de V1–V46
- Comentário ou javadoc que explique comportamento
- Qualquer arquivo novo ou editado acima de 1000 linhas
- Pull request, merge, comentário em issue

## Criteria

1. `GET /v1/places/recommendations` com `nextPageToken=invalido` responde **400** e `DefaultResponse.message` igual a `The pagination token is invalid or expired. Start again without nextPageToken.` Não devolve a primeira página.
2. `POST /v1/places/search` com query `nextPageToken` inválido responde o mesmo **400** e a mesma mensagem. Não devolve a primeira página.
3. Token malformado, Base64 sem HMAC e HMAC adulterado são inválidos nas duas rotas.
4. Token omitido, vazio ou em branco (`isBlank()`, inclusive `" "`) continua a primeira página nas duas rotas (200/404/204 conforme o resultado atual).
5. Token HMAC válido emitido pela primeira página continua a segunda página nas duas rotas.
6. Token inválido em recomendações não consulta `PlaceRepository`. Token inválido na busca não chama `GooglePlacesPort.textSearch` nem `PlaceRepository`.
7. Nearby com token inválido continua **400**. Discover com token inválido continua **422**.
8. OpenAPI de recomendações e de busca declara **400** com `error.places.pagination.token.invalid`. O 400 de recomendações conserva `missing`, `error.places.recommendation.out.of.range` e `error.places.recommendation.page.size.exceeded`.
9. A prova HTTP da issue roda contra Postgres migrado pelo Flyway (`IT_DATASOURCE_*`). H2 e Mockito sozinhos não fecham o critério.
10. Nenhuma migration V1–V46 é editada. Esta issue não adiciona `V47`.
11. O diff de produção fica em `decodeOffset`, `decodePagination` e nas descrições OpenAPI 400. Raio, `pageSize`, `range`, ranking, seed, ordem da busca e fotos ficam como em `6fcf079`.
12. Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas, salvo `GetRecommendedPlacesServiceTest`, que já tem 1206 e só troca o corpo do teste de token inválido.
13. `./mvnw clean verify` verde com `IT_DATASOURCE_*`.
14. Gate 2 Places: `RUN_PLACES_LIVE_IT=true ./scripts/run-places-live-it.sh` verde, porque o diff de produção inclui `SearchPlacesService`.

## Decisões acordadas

Marlon pediu execução autônoma. Cada item abaixo lista as opções, a recomendação adotada e o motivo. Criteria 1–14 assumem estes valores.

### A. Status HTTP do token inválido em recomendações e busca

- Opção 1: **400** + `DefaultResponse`, reusando `InvalidPaginationTokenException` e `InvalidPaginationTokenAdvice`, igual ao nearby.
- Opção 2: **422** + `StandardError`, igual ao discover.
- Opção 3: 400 em recomendações e 422 na busca.

**Adotada: opção 1.** A issue pede o mesmo contrato do nearby/discover e sugere `InvalidPaginationTokenException`. Essa exception já mapeia para 400. Discover usa 422 por causa do snapshot, que recomendações e busca não têm. Unificar discover neste bug aumentaria o escopo.

### B. Onde a busca lê `nextPageToken`

- Opção 1: só query param, como o controller e o OpenAPI atuais.
- Opção 2: também aceitar `nextPageToken` no JSON do body.
- Opção 3: query ou body, o que vier preenchido.

**Adotada: opção 1.** `SearchPlacesRequest` só tem `types` e `ordination`. O smoke OpenAPI exige `nextPageToken` entre os parameters. A frase “corpo” da issue descreve o POST; o parâmetro real é a query. Aceitar body seria contrato novo, fora do bug.

### C. O que conta como token inválido

- Opção 1: qualquer token presente que `PaginationTokenEncoder.decode` já rejeita (malformado, formato desconhecido, checksum).
- Opção 2: também amarrar o token a latitude/longitude/termo, como o nearby da #68.
- Opção 3: também expirar pelo timestamp que o encoder já grava.

**Adotada: opção 1.** O QA mostrou `invalido` caindo na primeira página. Vínculo e expiração são redesenho de cursor; a #94 já é dona da paginação da busca. Token HMAC válido de outra coordenada continua aceito neste trabalho, como hoje.

### D. Token omitido, vazio ou em branco

- Opção 1: omitido, vazio ou em branco (`isBlank()`) continua primeira página.
- Opção 2: em branco passa a ser 400.

**Adotada: opção 1.** Nearby e discover tratam `isBlank()` como primeira página. O controller usa `defaultValue = ""`. O encoder só devolve offset 0 para nulo/vazio; o service precisa de `isBlank()` para `" "` continuar primeira página depois que o `catch` deixar de engolir a falha.

### E. Onde nascem os testes novos

- Opção 1: classes novas para unidade de recomendações e para o IT Postgres; nos arquivos grandes, só substituir o teste que hoje espera primeira página.
- Opção 2: acrescentar casos em `GetRecommendedPlacesServiceTest` (1206 linhas) e `PlaceControllerTest` (918 linhas).
- Opção 3: provar só com `@WebMvcTest` / H2.

**Adotada: opção 1.** O teto é 1000 linhas. A issue e o pedido desta sessão exigem Postgres real + Flyway. Mockito cobre a regra de não consultar repositório/Google; o IT cobre o HTTP.

### F. Schema

- Opção 1: nenhuma migration.
- Opção 2: `V47` só se algum índice ou tabela nova aparecesse.

**Adotada: opção 1.** O bug é decode e contrato HTTP. V46 permanece a última migration.

## Fora de escopo

- Implementar neste passo; `/speckit.tasks`; `/speckit.implement`.
- Unificar discover em 400, ou nearby/discover no encoder antigo.
- Vínculo do token à busca, expiração, snapshot de recomendações/busca.
- Ler `nextPageToken` do JSON da busca.
- Irmãs #80–#85, #87–#99.
- Pull request, merge, comentário em issue.

## Próximo passo

Implementação numa sessão seguinte, a partir deste `plan.md` e de `checks.md`. Sem PR nesta revisão de lean-checks.
