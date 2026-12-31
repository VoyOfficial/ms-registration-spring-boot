# Detalhes de lugar local-first (Issue #84)

> Formato: `/speckit.lean-plan` (Problem · Flow · Impact · Relations · Surface · Landing · Criteria).
> Base: issue #84 (QA 31/12/2026 contra produção no Render, `develop` @6fcf079). Spec da V2: `specs/67-v2-nearby-local-first/`. Issues fechadas #67, #72, #73, #75 e comentários de decisão (`7654957975`, `7912476936`, `7912608991`, `7912609407`, `7912610275`, `7912610676`; L1–L14 da #72; A–G da #73). A #75 não tem comentário de decisão; o critério aceito está em `specs/75-strong-password-policy/`.
> Branch: `fix/84-place-details`. Slug: `specs/84-place-details/plan.md`.
> Feedforward desta conferência: Work Item `ISSUE-84`; sessão anterior `2026-12-31-issue-84-place-details-lean-plan`. Parent: nenhum. `.graphify/GRAPH_REPORT.md` ausente.
> Constituição em `.specify/memory/constitution.md` está no template vazio; os gates reais são `.cursor/rules/`.
> Irmãs do mesmo QA (#80–#99) correm em paralelo. Este plano fica só no detalhe `GET /v1/places/{placeId}`. Overlap explícito com #96 (registro de teste) e #98 (fotos ausentes).

## Problem

Quem sofre: o app mobile e qualquer cliente que abre a tela de detalhes a partir de `GET /v1/places/recommendations`. No QA de Gramado (`latitude=-29.3746`, `longitude=-50.8764`), 10 de 11 `googlePlaceId` recomendados devolvem **404** `Place informed not found in Google Places`. O id interno (ex.: `3`) devolve **422**. Os ids vindos do discover e da busca abrem com **200**, porque esses ids existem no Google. O registro de teste `ChIJSpaceAdvCanelaTest01` também falha no detalhe.

Causa no código em `develop` @6fcf079: `GetPlaceDetailsService` (linha 23) chama só `googlePlacesPort.getPlaceDetails(placeId)` e nunca lê `registration.place`. `PlaceController` (linhas 296–301) documenta o path como "Google Place Id" e repassa o valor. O seed V21 grava `google_place_id` nas recomendações; vários desses ids o Google já não reconhece, e o id interno nunca foi um Place Id do Google.

Verdade desejada: `GET /v1/places/{placeId}` busca primeiro na base local, por id interno ou por `googlePlaceId` (coluna ou vínculo `GOOGLE`). Achou linha pública: **200** com o contrato atual de `PlaceDetailsResponse`, sem chamar o Google. Não achou: o Google entra só como fallback de leitura. **404** quando o lugar não existe, inclusive se o path for numérico. A #67 já decidiu que a base própria é a fonte principal e o Google só enriquece lugar conhecido ou entra como último recurso.

## Flow

1. Cliente chama `GET /api/registration/v1/places/{placeId}` com `Authorization: Bearer <API_ACCESS_TOKEN>` quando `REQUIRE_API_TOKEN=true`. O filtro da API continua na frente. JWT de usuário não é exigido neste GET.
2. `PlaceController.getPlaceDetails` repassa o path ao `GetPlaceDetailsUseCase`. Sem regra de negócio no controller.
3. `GetPlaceDetailsService` normaliza o path (trim). Path vazio → `PlaceMissingException` (**404**, chave `place.missing`).
4. Resolução local, nesta ordem:
   - Path só com dígitos ASCII `'0'`–`'9'`: `PlaceRepository.findPlaceById`. Id interno ganha. Não consulta `google_place_id`, vínculo nem o Google com um número. Id interno inexistente → passo 9. Dígitos Unicode que não são ASCII não contam como id interno.
   - Path não numérico: `findPlaceByGooglePlaceId`.
   - Senão: `PlaceSourceLinkRepository.findBySourceAndExternalId(GOOGLE, placeId)` e `findPlaceById` do `place_id` do vínculo. Cobre linha cujo `google_place_id` da coluna está vazio e o id Google vive só em `place_source_link`.
5. Linha encontrada: `OwnBasePlaceMatcher.canonicalPublished` segue `merged_into_id` até o sobrevivente publicado. Ciclo, sobrevivente ausente ou `PENDING_REVIEW` → **404** `place.missing`, **sem** cair no Google. Linha publicada segue, inclusive fechada ou sem coordenada válida (`HardExclusionPolicy.hasValidCoordinates` falso, inclusive `(0,0)`): o detalhe de um id conhecido abre; as listas continuam aplicando `HardExclusionPolicy`.
6. Hit local: monta `PlaceDetails` com os campos já gravados em `place` (`id`, `googlePlaceId`, `name`, `about`, `contact`, `rating`, `userRatingsTotal`, `address`, `latitude`, `longitude`, `permanentlyClosed`). Galeria: `findAllPlacePhotoById` no id do sobrevivente publicado. Sem foto gravada, `photos` é lista vazia. `businessHours` é lista vazia: V16 deixou de persistir horário, e este plano não recria essa tabela. `Place.businessHours` é um único valor e não alimenta a lista do detalhe. `PlaceDetailsResponse.toPlaceDetailsResponse` passa a tratar `businessHours` nulo como lista vazia, para o hit local não virar 500.
7. Hit local **não** chama `GooglePlacesPort`. O seed cujo id o Google recusa abre pelo banco. Quota, TTL e revalidação mensal da #67 ficam no job, não neste GET.
8. Miss local e path **não** numérico: `googlePlacesPort.getPlaceDetails(placeId)`, o mesmo fallback de leitura de hoje. Sucesso → **200**. `PlaceDetailsNotFoundApiClientException`, `PlaceDetailsZeroResultsApiClientException` e `PlaceDetailsInvalidRequestApiClientException` viram **404** `place.missing`. **429**, **403** e **500** do Google permanecem. Este GET não persiste o resultado do Google.
9. Miss local e path numérico: **404** `place.missing`, sem Google. É o caso do QA `GET /v1/places/3` quando o id não existe, e também quando existe e o passo 4 já teria achado.
10. Resposta **200** continua `PlaceDetailsResponse` (`googlePlaceId`, `name`, `about`, `contact`, `businessHours`, `rating`, `userRatingsTotal`, `principalPhoto`, `photos`, `address`, `latitude`, `longitude`). Campo `id` interno entra como aditivo no hit local. `googlePlaceId` pode vir nulo em lugar OSM/FSQ/Cadastur/curador sem vínculo Google.

## Impact

**Muda**

- Detalhe lê a base local primeiro. Recomendação cujo `googlePlaceId` está em `place` abre com **200**, mesmo quando o Google devolve not found.
- Path com id interno publicado abre com **200**. Id interno inexistente passa de **422** para **404**.
- OpenAPI do path deixa de dizer só "Google Place Id".
- `GetPlaceDetailsService` passa a depender de `PlaceRepository`, `PlaceSourceLinkRepository` e `OwnBasePlaceMatcher`, além de `GooglePlacesPort`.

**Não muda**

- `GET /v1/places`, `GET /v1/places/discover`, `POST /v1/places/search`, `GET /v1/places/recommendations` (ranking, raio, paginação, seed, exclusões).
- Contrato de campos já existentes em `PlaceDetailsResponse`. Galeria continua só no detalhe; listas continuam com a foto principal.
- Login (#72), rate limit (#73), senha forte (#75), JWT, `API_ACCESS_TOKEN`.
- Jobs V2, ingestão OSM/FSQ/Cadastur, LocalScore, quota por destino, TTL de 30 dias, revalidação mensal.
- Schema: nenhuma migration. V1–V46 intactas. Sem V47 nesta issue. Se uma irmã adicionar V47+ em paralelo, o detalhe continua lendo o schema já existente.
- App mobile.

**Overlap com irmãs (fora deste Landing)**

- **#96** remove ou desativa `ChIJSpaceAdvCanelaTest01` com migration nova. Enquanto a linha existir e estiver publicada, o detalhe deste plano abre **200** pelo banco. Esta issue não apaga o seed e não edita V21/V22.
- **#98** trata foto ausente nas listas de recomendações e discover. O detalhe devolve a galeria já gravada em `place_photos`. Não baixa foto nova, não preenche `principal_photo` do seed, não muda o teto de 150 KB das listas.
- **#81** (base própria vazia / jobs) e **#80** / **#82** (local-first nas listas) não entram aqui. O detalhe só lê o que já está em `place`.
- **#90** (recomendações em São Paulo 404) é outro endpoint.

## Relations

| Peça | Reuso vs criação |
| --- | --- |
| `GetPlaceDetailsUseCase` / `GetPlaceDetailsService` | **Editar** — local-first, fallback Google, 404 |
| `PlaceRepository.findPlaceById` / `findPlaceByGooglePlaceId` / `findAllPlacePhotoById` | **Reuso** |
| `PlaceSourceLinkRepository.findBySourceAndExternalId` | **Reuso** — vínculo `GOOGLE` |
| `OwnBasePlaceMatcher.canonicalPublished` | **Reuso** — cadeia `merged_into_id` e visibilidade |
| `HardExclusionPolicy` | **Reuso só nas listas.** Detalhe de linha publicada fechada ou sem coordenada continua **200** |
| `GooglePlacesPort.getPlaceDetails` | **Reuso** — só no miss local de path não numérico |
| `PlaceMissingException` + `place.missing` | **Reuso** — 404 já mapeado em `ExceptionHandlerAdvice` |
| `PlaceDetails` / `PlaceDetailsResponse` | **Editar** — fábrica a partir de `Place` + fotos; `businessHours` nulo vira lista vazia; `id` aditivo |
| `PlaceController` | **Editar** — OpenAPI do path e do 404 |
| `Place` / `PlaceModel` / `registration.place` / `place_photos` / `place_source_link` | **Reuso** — leitura |
| Flyway | **Nenhuma** migration nova |
| Tipo novo de UseCase, Service, Validator ou tabela | **Não criar** |

Busca de reuso: o lookup por id, por `google_place_id` e por vínculo já existe. `PlaceMissingException` já responde 404. Não há segundo endpoint de detalhe.

## Surface

Contexto: `/api/registration`.

**`GET /v1/places/{placeId}`**

Path: id interno decimal (`3`) ou id externo (`googlePlaceId`, inclusive o do seed). Sem query nova.

| Status | Quando |
| --- | --- |
| 200 | Linha local pública encontrada (inclusive fechada ou sem coordenada válida), ou miss local e o Google devolve o lugar. Corpo `PlaceDetailsResponse`. Hit local inclui `id` aditivo. |
| 404 | Lugar inexistente na base e no Google; path numérico inexistente; `PENDING_REVIEW`; cadeia de fusão sem sobrevivente publicado; Google not found / zero results / invalid request depois do miss local. Linha local não publicável não cai no Google. Chave `place.missing` (`Place was not found`). |
| 401 | `REQUIRE_API_TOKEN=true` e Bearer ausente ou inválido. Igual hoje. |
| 429 / 403 / 500 | Só no fallback Google, com o mapeamento atual (`OverQueryLimit`, `RequestDenied`, erro inesperado). |

O 422 `error.places.api.details.invalid.request.message` deixa de ser a resposta de id interno ou de Place Id inválido neste GET. O 204 de zero results do detalhe também passa a 404, alinhado ao "404 só quando o lugar não existe" da issue. Listas nearby/discover/search mantêm os próprios 204.

i18n: reusa `place.missing`. Sem chave nova.

OpenAPI: `PlaceController` descreve o path como id interno ou `googlePlaceId`; 200; 404 `place.missing`; 429/403/500 do fallback Google. `OpenApiDocsSmokeTest` deixa de exigir 204/422 neste GET e passa a exigir 404.

## Landing

Só o que a implementação cria ou edita. Sem código de produção neste passo.

**domain**

- `service/GetPlaceDetailsService.java` — lookup local, `canonicalPublished`, montagem, fallback Google, `PlaceMissingException`
- `entity/PlaceDetails.java` — `id` aditivo; fábrica `fromLocal(Place, List<PlacePhoto>)` com `businessHours` vazia

**application**

- `controller/PlaceController.java` — OpenAPI do `GET /{placeId}`
- `controller/response/PlaceDetailsResponse.java` — `id` aditivo; `businessHours` nulo → lista vazia

**infrastructure**

- Nenhuma classe nova. Repositórios e `GooglePlacesAdapter` ficam como estão, salvo se o fallback precisar só de ajuste de teste.

**docs** (na implementação, não neste plano)

- `docs/changes/2026-12-31-place-details-local-first.md`

**testes** (Postgres real + Flyway, `IT_DATASOURCE_*` / `NearbyV2PostgresSupport` ou `PostgresItSupport`; provas HTTP em `./mvnw test -Dtest=PlaceDetailsHttpPostgresTest`; H2 e Mockito sozinhos não fecham a issue)

- `GetPlaceDetailsServiceTest` — hit por `googlePlaceId` não chama Google; hit por id interno; hit por vínculo `GOOGLE` quando a coluna está vazia; miss local chama Google; miss numérico não chama Google nem `findPlaceByGooglePlaceId`; `PENDING_REVIEW` → `PlaceMissingException` sem Google; absorvida resolve o sobrevivente publicado; cadeia sem sobrevivente → `PlaceMissingException` sem Google; linha publicada fechada ou `(0,0)` ainda devolve detalhe; Google not found / zero results / invalid request no miss → `PlaceMissingException`; 429/403/500 do Google no miss permanecem; fallback Google não chama `savePlace`
- `PlaceDetailsResponseTest` — `businessHours` nulo não quebra; `id` serializa; chave da API continua fora da URL da foto
- `PlaceControllerTest` — 200/404 com use case mockado (`PlaceMissingException`); os casos atuais de zero results **204** e invalid request **422** do detalhe passam a **404** `place.missing`. O arquivo tem 918 linhas: reescrever os testes existentes, sem acrescentar bateria nova. Qualquer caso HTTP extra vai para `PlaceDetailsHttpPostgresTest`. O arquivo fica ≤ 1000 linhas
- `PlaceDetailsHttpPostgresTest` (novo, Surefire, mesmo padrão de `NearbyV2*HttpPostgresTest`) — MockMvc + Postgres migrado pelo Flyway até a última versão presente (`NearbyV2PostgresSupport` ou `PostgresItSupport`; `IT_DATASOURCE_*`). Failsafe **não** executa `*HttpPostgresTest`. Cada `google_place_id` do seed V21/V22 ainda presente em `place`, inclusive `ChIJSpaceAdvCanelaTest01` enquanto a linha existir, responde **200** com `GooglePlacesPort` mockado para falhar se chamado; `GET /v1/places/{id}` do mesmo seed responde **200** com `id`; id interno inexistente **404** sem Google; `googlePlaceId` inventado com Google mock em not found **404**; linha `PENDING_REVIEW` **404** sem Google; absorvida com sobrevivente publicado devolve o sobrevivente; cadeia sem sobrevivente **404**; vínculo `GOOGLE` com coluna `google_place_id` vazia abre **200**; linha OSM sem `google_place_id` abre pelo id interno com `googlePlaceId` nulo; linha publicada fechada ou `(0,0)` abre **200**; galeria gravada aparece no detalhe; galeria vazia devolve `photos: []` sem chamar download de foto; `businessHours` sai `[]`; fallback Google de miss não grava linha nova em `place`
- `OpenApiDocsSmokeTest` — 404 no detalhe; deixa de exigir 204/422 neste GET
- `ArchitectureFitnessTest` verde
- `./mvnw clean verify` verde com `IT_DATASOURCE_*`

**fora do Landing**

- Remover ou desativar `ChIJSpaceAdvCanelaTest01` (#96)
- Buscar ou gravar foto que falta nas listas (#98)
- Ingestão OSM/FSQ/Cadastur, jobs, LocalScore (#80, #81, #82)
- Recriar persistência de `business_hours`
- Migration Flyway, inclusive V47
- Edição de V1–V46
- Comentário ou javadoc que explique comportamento
- Arquivo com mais de 1000 linhas (`PlaceController` hoje 528; `PlaceControllerTest` hoje 918; `ExceptionHandlerAdvice` 764, e este plano não precisa editá-lo)
- Segredo em código ou migration

## Criteria

1. `GET /v1/places/{googlePlaceId}` de um lugar publicado na base local responde **200** com nome, endereço, coordenadas, `googlePlaceId` e `id` interno aditivo, sem chamar `GooglePlacesPort`. Linha publicada fechada ou sem coordenada válida também abre **200**.
2. Os `googlePlaceId` do seed de recomendações V21/V22 ainda presentes em `place`, inclusive `ChIJSpaceAdvCanelaTest01` enquanto a linha existir, abrem **200** pelo banco mesmo quando o mock do Google lança not found.
3. `GET /v1/places/{id}` com id interno publicado responde **200**. Id interno inexistente responde **404** `place.missing`, não **422**, e não consulta o Google.
4. Path que não é id interno nem `google_place_id` ainda resolve pelo vínculo `place_source_link` (`source=GOOGLE`), inclusive com a coluna `google_place_id` vazia.
5. Miss local de path não numérico consulta o Google. Sucesso → **200**. Not found, zero results ou invalid request → **404** `place.missing`. 429/403/500 do Google permanecem. O fallback não persiste o lugar.
6. Linha `PENDING_REVIEW` e cadeia `merged_into_id` sem sobrevivente publicado respondem **404** sem chamar o Google. Absorvida com sobrevivente publicado devolve o sobrevivente.
7. Hit local devolve a galeria já gravada em `place_photos`. Sem foto, `photos` é lista vazia. Este GET não baixa foto nova.
8. `businessHours` ausente no hit local sai como lista vazia, sem 500. `PlaceDetailsResponse` aceita `businessHours` nulo. `id` aditivo serializa no hit local.
9. OpenAPI do detalhe documenta id interno ou `googlePlaceId` e **404**. `./mvnw test -Dtest=ArchitectureFitnessTest,ApiDocumentationValidatorTest,OpenApiDocsSmokeTest` verde.
10. Provas HTTP da issue contra Postgres migrado pelo Flyway até a última versão presente, no Surefire (`*HttpPostgresTest`). Mockito ou H2 sozinhos não fecham o critério. Failsafe não executa `PlaceDetailsHttpPostgresTest`.
11. Nenhuma migration V1–V46 é editada. Esta issue não adiciona migration. #96 continua dona da remoção do registro de teste.
12. Nearby, discover, search e recommendations permanecem com o contrato atual. Esta issue não baixa foto para lista (#98).
13. Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas, inclusive `PlaceControllerTest`.
14. `./mvnw clean verify` verde com `IT_DATASOURCE_*`.

## Decisões acordadas

Marlon pediu execução autônoma. Cada ponto aberto lista opções, a recomendação e o valor adotado.

### A. Ordem da fonte no detalhe

- Opção 1: continuar só no Google.
- Opção 2: base local primeiro (id interno, `google_place_id`, vínculo `GOOGLE`); Google só no miss.
- Opção 3: só base local, sem fallback Google.

**Adotado: opção 2.** É a sugestão da issue e a regra da #67 (base própria primeiro; Google sob demanda). Discover e busca continuam abrindo ids que ainda não estão no banco.

### B. Como interpretar o path

- Opção 1: path só como `googlePlaceId`; id interno continua 422.
- Opção 2: dígitos → id interno; senão `google_place_id`; senão vínculo `GOOGLE`.
- Opção 3: dois endpoints, um para id interno e outro para Google.

**Adotado: opção 2.** O QA chama os dois formatos no mesmo path. Id interno ganha quando o path é só dígitos. Path numérico inexistente responde 404 sem lookup de `google_place_id` e sem Google. Place Id do Google não é só dígitos.

### C. Hit local e chamada ao Google

- Opção 1: ler o banco e ainda assim atualizar pelo Google.
- Opção 2: hit local serve o snapshot gravado e não chama o Google.
- Opção 3: chamar o Google só se `google_expires_at` estiver vencido; se o Google falhar, cair no snapshot.

**Adotado: opção 2.** O bug de produção é o Google recusar o id do seed. Qualquer chamada no hit reabre o 404. TTL e revalidação da #67 continuam no `GoogleRevalidationJob`.

### D. Status de lugar inexistente

- Opção 1: manter 404 do Google para Place Id e 422 para id interno inválido.
- Opção 2: **404** `place.missing` para qualquer id inexistente, inclusive numérico; Google not found / zero results / invalid request no fallback também viram 404.
- Opção 3: 404 com a mensagem antiga `error.places.api.not.found.message`.

**Adotado: opção 2.** A issue pede 404 quando o lugar não existe, inclusive id numérico. `place.missing` já é o 404 da V2.

### E. Visibilidade, fusão e exclusão dura no detalhe

- Opção 1: devolver qualquer linha local, inclusive `PENDING_REVIEW` e absorvida.
- Opção 2: seguir `merged_into_id` até sobrevivente publicado; `PENDING_REVIEW` → 404; fechado ou sem coordenada ainda abre o detalhe.
- Opção 3: aplicar `HardExclusionPolicy` inteira e devolver 404 também para fechado ou coordenada inválida.

**Adotado: opção 2.** A API pública não revela fila de revisão. Detalhe de id conhecido não é lista: fechar o lugar ou faltar coordenada não impede ler o que já está gravado. As listas seguem `HardExclusionPolicy`.

### F. Fotos e horários no hit local

- Opção 1: no detalhe, baixar galeria e horários no Google mesmo no hit local.
- Opção 2: devolver só o que já está em `place` / `place_photos`; galeria vazia e `businessHours` vazia são aceitáveis.
- Opção 3: recriar persistência de horário e preencher foto faltante neste GET.

**Adotado: opção 2.** A opção 1 reabre o 404 do seed. A opção 3 invade a #98 e reabre schema que a V16 abandonou. Galeria vazia no detalhe não é o bug das listas (#98).

### G. Registro de teste `ChIJSpaceAdvCanelaTest01`

- Opção 1: esta issue remove o registro.
- Opção 2: enquanto a linha existir, o detalhe abre **200** pelo banco; a remoção fica na #96.
- Opção 3: detalhe desse id continua 404 de propósito.

**Adotado: opção 2.** A #84 é o detalhe local-first. A #96 é o seed de teste em produção.

### H. Persistência no fallback Google

- Opção 1: GET de detalhe grava o lugar devolvido pelo Google, como nearby/search.
- Opção 2: fallback só lê; não persiste.
- Opção 3: persiste só o `place_id`.

**Adotado: opção 2.** GET permanece leitura. Persistência de descoberta continua em nearby, search e fallback V2.

### I. Schema

- Opção 1: V47 para colunas novas de detalhe ou horário.
- Opção 2: nenhuma migration; ler colunas e fotos já existentes.
- Opção 3: V47 só para apagar o registro de teste.

**Adotado: opção 2.** O detalhe cabe no schema atual. V47, se outra irmã precisar, não é desta issue. A opção 3 é a #96.

### J. Campo `id` na resposta

- Opção 1: manter `PlaceDetailsResponse` sem id interno.
- Opção 2: acrescentar `id` aditivo; clientes antigos ignoram.
- Opção 3: trocar `googlePlaceId` pelo id interno.

**Adotado: opção 2.** O QA e o app já usam os dois identificadores. Campo aditivo não quebra o contrato. `googlePlaceId` permanece, inclusive nulo quando não houver vínculo Google.

## Fora de escopo

- Implementar neste passo; `/speckit.tasks`; `/speckit.implement`; `/speckit.lean-checks` de código.
- Remover o registro de teste (#96), fotos das listas (#98), base própria vazia (#81), ranking local-first (#80, #82).
- Recriar `business_hours`, persistir fallback Google, mudar listas V1/V2.
- Pull request, merge, comentário em issue.

## Próximo passo

Implementação numa sessão nova com `/speckit.lean-checks`. Sem código de produção e sem pull request neste passo.
