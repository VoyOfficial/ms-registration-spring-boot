# Salvar lugar do Google com nome acima de 50 caracteres (Issue #91)

> Formato: `/speckit.lean-plan` (Problem · Flow · Impact · Relations · Surface · Landing · Criteria).
> Base: issue #91, QA de 31/12/2026 contra produção no Render, `develop` @ `6fcf079`. Sem comentários na issue. Sem parent.
> Branch: `fix/91-place-name-length`. Slug: `specs/91-place-name-length/`.
> Feedforward: Work Item `ISSUE-91` e sessão anterior desta issue não existiam. Constituição em `.specify/memory/constitution.md` está no template vazio; os gates reais são `.cursor/rules/`.
> Irmãs #80–#99 correm em paralelo nas próprias branches. Este plano fica no overflow de texto de `registration.place` alimentado pelo Google. Não implementa ranking local-first, fotos, paginação, login nem dedup HTTP.
> Última migration em `develop`: `V46__login_attempt.sql`. Schema só muda com `V47__widen_place_google_text.sql` (renumerar antes do merge se outra irmã gravar V47 primeiro). V1–V46 intactas.

## Problem

Quem sofre: o app e qualquer cliente de `POST /v1/places/search`, nearby e cadastro patrocinado. No QA, a busca `"restaurante"` em Gramado (`-29.3746`, `-50.8764`) recebeu do Google o nome `Toda Hora Borges de Medeiros: Restaurante, Conveniência e Delivery` (66 caracteres). A gravação falhou com `value too long for type character varying(50)`.

Causa: `registration.place.name` nasceu `varchar(50)` em `V7__create_table_place.sql` linha 5 e nunca foi alargada. A curadoria HTTP limita o nome a 50 (`CuratorPlaceRequest` `@Size(max = 50)`), mas o Google não. `SearchPlacesService.persistGooglePlaces` chama `PlacePersistService.saveIfAbsent`, que grava o nome cru. `GetNearbyPlacesService` usa o mesmo `saveIfAbsent`. `PlaceRegistryService` grava o nome e o endereço do Place Details sem clip. O fallback V2 e a ingestão de dados abertos evitam o 500 cortando o nome em `PlaceRowDefaults.NAME_LIMIT = 50` e o endereço em `ADDRESS_LIMIT = 100`; o lugar entra truncado, e o matcher de base própria depende desse corte (`DiscoverHttpPostgresTest.fallbackMatchesClippedLongName`, `NearbyV2Round16HttpPostgresTest`).

O mesmo risco vale para outras colunas de texto de `place` que recebem dado do Google:

| Coluna | Tipo atual | Origem Google | Risco |
| --- | --- | --- | --- |
| `name` | `varchar(50)` NOT NULL | `PlacesSearchResult.name`, `PlaceDetails.name` | Confirmado no QA. `saveIfAbsent` e o registry não cortam. |
| `address` | `varchar(100)` NOT NULL | `vicinity` / `formattedAddress` | Alto. `saveIfAbsent` só troca `null` por `""`; não corta. Endereço formatado com país passa fácil de 100. O seed V21 já grava 84 caracteres em `Garden Park Gramado`. Fallback e upsert cortam em 100 e perdem o sufixo. |
| `city` | `varchar(30)` | `PlaceRegistryService.extractCityOfPlaceDetails` | Real. `Vila Bela da Santíssima Trindade` tem 32 caracteres. Search/nearby em geral deixam `city` nulo. |
| `contact` | `varchar(20)` | `PlaceDetails.formattedPhoneNumber` no registry | Real. `+55 (54) 99999-1234` tem 19; um ramal ou formato internacional passa de 20. Search/nearby gravam `""`. |
| `google_types` | `varchar(500)` | `String.join(",", types)` em `Place.toNearbyPlace` | Baixo no caso típico; o join não tem teto. Nearby ainda concatena o tipo pedido. |
| `google_place_id` | `varchar(255)` | `placeId` | Baixo. Google recomenda 255. `place_source_link.external_id` também é `varchar(255)`. |
| `about` | `TEXT` (V13) | `editorialSummary.overview` | Sem overflow de varchar. |
| `principal_photo` / `principal_photo_url` | `TEXT` | photo reference / URL | Sem overflow de varchar. |
| `state` | `varchar(2)` | o fluxo Google atual não grava `state` | Fora do persist Google desta issue. |
| `document` | `varchar(20)` | coluna legado, fora do `PlaceModel` | Fora. |
| `category` | `varchar(120)` | dados abertos / curador, não o nearby Google | Fora do persist Google. |
| `place_photos.photo_reference` / `photo_url` / `html_attributions` | `TEXT` | fotos Google | Já alargadas (V8/V10). |

Verdade desejada: o lugar do QA grava com o nome completo. Search, nearby, fallback, revalidação e registry persistem nome, endereço, cidade, contato e tipos do Google sem `value too long`. A resposta HTTP devolve o nome completo. A curadoria continua aceitando no máximo 50 caracteres no POST. Linhas OSM já gravadas com nome cortado em 50 continuam casando com o hit Google de nome longo.

## Flow

1. Cliente chama `POST /api/registration/v1/places/search` com API token e `{ "query" }` mais latitude/longitude, como no QA. Query HTTP continua `place`, `latitude`, `longitude`.
2. `PlaceController` → `SearchPlacesService`. Página incompleta dispara `GooglePlacesPort.textSearch`. `Place.toNearbyPlace` copia `name`, `vicinity`/`formattedAddress`, `placeId` e `google_types` sem clip.
3. `persistGooglePlaces` chama `PlacePersistService.saveIfAbsent`. Hoje o insert estoura `name varchar(50)` (e pode estourar `address varchar(100)`). Depois da V47 o insert grava o texto completo até o novo teto.
4. `saveIfAbsent` aplica `PlaceRowDefaults` com os tetos novos (decisão D) só como rede de segurança acima de 255 / tipos acima do novo teto. Não corta mais em 50/100.
5. Nearby (`GET /v1/places`) persiste pelo mesmo `saveIfAbsent`. Fallback discover/nearby (`GoogleFallbackService`) deixa de cortar em 50/100 e grava o nome/endereço completos via `upsertPreservingOrigin`.
6. `OwnBasePlaceMatcher` compara `PlaceNameNormalizer.matchKey`. Hit Google com nome completo continua casando linha OSM cujo nome gravado é o prefixo de 50 caracteres (decisão F). No match, o upsert pode atualizar o nome para o valor completo.
7. `POST /v1/places` (registry patrocinado) grava `PlaceDetails.name`, `formattedAddress`, cidade extraída e `formattedPhoneNumber` nas colunas alargadas.
8. Revalidação (`GoogleRevalidationService`) que reescreve `address` a partir de Place Details deixa de truncar em 100.
9. Sucesso da busca: **200** com o lugar e o nome completo, ou **204** se a busca vazia continuar vazia. Persistência deixa de registrar `Failed to persist place` por overflow. Token de API ausente continua **401**. Corpo/query inválidos continuam **400**.
10. `POST /v1/admin/places` (curadoria) com nome de 51 caracteres continua **422**. Nome de até 50 continua o fluxo atual.

Erro residual: valor acima do novo teto da coluna é cortado no teto novo, sem 500. Não há chave i18n nova.

## Impact

**Muda**

- `name` passa a `varchar(255)`; o nome do QA grava inteiro.
- `address` passa a `varchar(255)`; `city`, `contact` passam a `varchar(255)`; `google_types` passa a `TEXT`.
- `PlaceRowDefaults` sobe `NAME_LIMIT` e `ADDRESS_LIMIT` para 255 e ganha teto de `google_types` alinhado à coluna `TEXT` (sem clip prático, ou clip alto documentado no Criteria).
- `saveIfAbsent` passa a aplicar esses tetos no nome, endereço e tipos, como rede de segurança.
- Fallback, ingestão e curadoria que já chamam `PlaceRowDefaults` passam a gravar o texto completo até 255.
- Matcher de base própria aceita o prefixo histórico de 50 caracteres.
- Testes V2 que exigem nome/endereço cortados em 50/100 passam a exigir o valor completo, mantendo o reuso da linha OSM.
- OpenAPI da curadoria continua citando máximo 50 no request; a resposta de place já é string livre.

**Não muda**

- Contrato HTTP de search/nearby/discover/details/registry: mesmos paths, status e envelopes.
- `@Size(max = 50)` em `CuratorPlaceRequest`.
- `state varchar(2)`, `document`, `category`, fotos `TEXT`, `google_place_id varchar(255)`.
- Migrations V1–V46.
- Ranking local-first (#80/#82), fotos (#98), paginação (#86/#94), JWT (#99), base própria (#81).
- App mobile.

**Ordem de integração**

- Implementar nesta branch a partir de `develop` @ `6fcf079`.
- Se outra irmã mergear `V47` antes, renumerar esta migration para o próximo livre. Não editar migration já aplicada.
- Não abrir PR neste passo de plano.

## Relations

| Peça | Reuso vs criação |
| --- | --- |
| `Place` / `PlaceModel` / `RelationalPlaceRepository` | **Reuso** — passam a persistir strings mais longas; `PlaceModel.name` já não declara `length` |
| `PlacePersistService.saveIfAbsent` | **Editar** — aplicar tetos novos; hoje não corta `name` nem `address` |
| `PlacePersistService.upsertPreservingOrigin` | **Editar** — nome completo; endereço no teto novo |
| `PlaceRowDefaults` | **Editar** — tetos 50/100 → 255 |
| `GoogleFallbackService` | **Reuso** — já chama `PlaceRowDefaults`; o clip muda com os tetos |
| `SearchPlacesService` / `GetNearbyPlacesService` | **Reuso** — persistência já passa por `saveIfAbsent` |
| `PlaceRegistryService` | **Reuso** — insert direto; a coluna alargada basta |
| `GoogleRevalidationService` / `PlaceEnrichmentService` | **Reuso** — upsert já existente |
| `OwnBasePlaceMatcher` / `PlaceNameNormalizer` | **Editar** o matcher para o prefixo histórico de 50 |
| `CurationService` / `OpenDataIngestionService` | **Reuso** — já clipam via `PlaceRowDefaults`; passam a 255 |
| `CuratorPlaceRequest` | **Intocado** — `@Size(max = 50)` |
| Flyway | **Criar** `V47__widen_place_google_text.sql` |
| Tipo novo de UseCase / porta / exception | **Não criar** |

Busca de reuso: o clip já existe em `PlaceRowDefaults`. Não há validador de tamanho no persist Google. O 500 atual vaza do JDBC/Hibernate; search e nearby engolem a exception e só logam.

## Surface

Contexto: `/api/registration`.

**`POST /v1/places/search`**

| Status | Quando |
| --- | --- |
| 200 | Há itens. Nome do Google com mais de 50 caracteres volta completo. O lugar fica gravado. |
| 204 | Busca sem itens, como hoje. |
| 400 | Query inválida, como hoje. |
| 401 | API token ausente quando `REQUIRE_API_TOKEN=true`. |

**`GET /v1/places`** (nearby) e **`GET /v1/places/discover`**: mesmos status de hoje. Hit Google com nome > 50 grava e, no fallback, continua reusando a linha OSM de nome historicamente cortado.

**`POST /v1/places`**: registry com nome/endereço/cidade/telefone Google acima dos tetos antigos grava. Elegibilidade e 403/409 permanecem.

**`POST /v1/admin/places`**: nome > 50 continua **422**. Sem mudança de contrato.

**`GET /v1/places/{placeId}`**: details não persistem; fora do overflow de insert.

i18n: nenhum.

OpenAPI: sem status novo. Curadoria mantém máximo 50 no request.

## Landing

Só o que a implementação cria ou edita. Sem código de produção neste passo.

**domain**

- `service/PlaceRowDefaults.java` — `NAME_LIMIT = 255`, `ADDRESS_LIMIT = 255`; clip de `googleTypes` só se o valor for absurdo; `city`/`contact` no persist do registry
- `service/PlacePersistService.java` — `saveIfAbsent` aplica os tetos novos em nome, endereço e tipos; `upsertPreservingOrigin` deixa de cortar nome/endereço em 50/100
- `service/OwnBasePlaceMatcher.java` — match do nome completo ou do prefixo histórico de 50
- `service/PlaceRegistryService.java` — só se o clip de cidade/contato ficar aqui; preferir `PlaceRowDefaults` + persistência

**application**

- nenhum contrato HTTP novo
- `CuratorPlaceRequest` intocado

**infrastructure**

- `db/migration/V47__widen_place_google_text.sql` — `ALTER COLUMN name TYPE varchar(255)`, `address TYPE varchar(255)`, `city TYPE varchar(255)`, `contact TYPE varchar(255)`, `google_types TYPE TEXT`. Sem backfill: alargar varchar preserva os valores. Sem segredo.
- `model/PlaceModel.java` — só se for preciso declarar `@Column(length = 255)` / `columnDefinition = "TEXT"` para alinhar ao schema; `ddl-auto` de produção não alargou `name`, então a migration é a fonte da verdade

**docs**

- `docs/changes/2026-12-31-place-name-length.md` — migration e persistência Google (`.cursor/rules/documentation.mdc`)

**testes** (Postgres real + Flyway, `NearbyV2PostgresSupport` / `PostgresItSupport` / `IT_DATASOURCE_*`; H2, repositório em memória e Mockito sozinhos **não** fecham a issue)

- `PlaceGoogleTextLengthIT` (ou `*PostgresTest` no padrão V2) — Flyway até V47; `character_maximum_length` de `name`/`address`/`city`/`contact` = 255; `google_types` é `text`; insert JDBC do nome do QA (66 chars) e de endereço > 100; `saveIfAbsent` / search HTTP com `GooglePlacesPort` stub devolvendo o nome do QA grava a linha e a busca seguinte lê o nome completo; nearby `saveIfAbsent` com o mesmo nome; registry persiste cidade de 32 e telefone > 20; valor de 256 caracteres no nome é cortado em 255 sem 500
- `DiscoverHttpPostgresTest` / `NearbyV2Round16HttpPostgresTest` — fallback grava nome e endereço completos; linha OSM com prefixo de 50 ainda casa; linha OSM nova da ingestão deixa de nascer cortada em 50
- `PlacePersistServiceTest` — unidade: `saveIfAbsent` não corta o nome do QA; corta só acima de 255
- `PlaceRegistryIntegrationTest` — nome Google > 50 no Postgres migrado
- ITs V2 e search já existentes continuam verdes
- `ArchitectureFitnessTest` continua verde
- `./mvnw clean verify` verde com `IT_DATASOURCE_*`
- Gate 2 live Google: a mudança é persistência/schema, não adapter/client; o IT stubado no Postgres prova o overflow. Live IT só se o Landing acabar editando adapter, client, nearby/search além do persist.

**fora do Landing**

- Edição de V1–V46
- Alargar `state`, `document`, `category`, `google_place_id`
- Subir o `@Size` da curadoria
- Issues irmãs #80–#90 e #92–#99
- Comentário ou javadoc que explique comportamento
- Arquivo com mais de 1000 linhas
- Segredo em código ou migration

## Criteria

1. Depois do Flyway até V47, `registration.place.name` é `varchar(255)`. Insert do nome `Toda Hora Borges de Medeiros: Restaurante, Conveniência e Delivery` (66 caracteres) não falha.
2. `POST /v1/places/search` com Google stub devolvendo esse nome responde **200**, grava a linha com o nome completo e não loga falha de persistência por overflow.
3. Nearby (`saveIfAbsent`) grava o mesmo nome completo no Postgres migrado.
4. `address` é `varchar(255)`. `saveIfAbsent` grava endereço Google com mais de 100 caracteres por inteiro. Fallback deixa de gravar `substring(0, 100)`.
5. `city` e `contact` são `varchar(255)`. Registry grava cidade com 32 caracteres e telefone com mais de 20.
6. `google_types` é `TEXT`. Join de tipos Google persiste sem `value too long`.
7. Fallback discover reusa linha OSM cujo nome gravado é o prefixo de 50 caracteres do nome Google longo, e a linha OSM passa a poder guardar o nome completo depois do match.
8. `CuratorPlaceRequest` continua recusando nome com 51 caracteres (**422**).
9. Nome com 256 caracteres não derruba o persist: grava 255. V1–V46 não são editadas. A migration nova não contém segredo.
10. ITs da issue rodam contra Postgres real migrado pelo Flyway (`ddl-auto=none`). H2 e Mockito sozinhos não fecham o critério.
11. Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas.
12. `./mvnw clean verify` verde com `IT_DATASOURCE_*`. Testes V2 de clip 50/100 são atualizados para o novo contrato e ficam verdes.

## Decisões acordadas

Marlon pediu execução autônoma. Cada item lista opções, a recomendação e o valor adotado.

### A. Truncar o nome ou alargar a coluna

1. Continuar truncando em 50 em todos os persists Google (`PlaceRowDefaults` em `saveIfAbsent`).
2. Alargar `name` e gravar o nome completo do Google.
3. Alargar e ainda truncar na resposta HTTP.

**Recomendação: 2.** O resultado esperado da issue é salvar o lugar normalmente; o nome do QA tem 66 caracteres e é o rótulo que o app mostra. Truncar esconde o overflow e piora busca por nome.

**Adotado: 2.**

### B. Largura de `name`

1. `varchar(255)`, como a issue sugere e como o default Hibernate de `String`.
2. `varchar(512)`.
3. `TEXT`.

**Recomendação: 1.** Cobre nomes reais do Google, alinha com `google_place_id` e com o default JPA, e evita `ddl-auto` tentar reescrever `TEXT` para `varchar(255)`.

**Adotado: 1.** Teto de segurança 255 no `PlaceRowDefaults`.

### C. Outras colunas Google com risco de overflow

1. Só `name`, escopo literal da issue.
2. Alargar também `address`, `city`, `contact` e `google_types`, que o persist Google escreve.
3. Passar todo texto Google de `place` para `TEXT`.

**Recomendação: 2.** `saveIfAbsent` grava `address` cru; o registry grava cidade e telefone crus; `google_types` é join sem teto. Deixar essas colunas reproduz o mesmo 500 no próximo QA.

**Adotado: 2.** `address`/`city`/`contact` → `varchar(255)`; `google_types` → `TEXT`. `state`, `document`, `category` e `google_place_id` ficam como estão.

### D. `PlaceRowDefaults` depois de alargar

1. Manter clip 50/100 (o fallback continua truncando; search/nearby passam a caber na coluna).
2. Subir os tetos para 255 e usar o clip só como rede acima da coluna.
3. Remover o clip e deixar o banco ser a única rede.

**Recomendação: 2.** Um só teto para fallback, ingestão, curadoria e persist Google. Search deixa de ser o único caminho que grava nome longo.

**Adotado: 2.**

### E. Limite HTTP da curadoria

1. Manter `@Size(max = 50)`.
2. Subir a curadoria para 255.
3. Remover o máximo do request.

**Recomendação: 1.** A issue separa curadoria (limite 50) de nome Google. O POST de curador continua curto.

**Adotado: 1.**

### F. Match de linhas OSM já cortadas em 50

1. Comparar só o nome completo; linhas OSM antigas deixam de casar e o fallback cria duplicata Google.
2. Matcher aceita igualdade do nome completo ou do prefixo histórico de 50 caracteres; persistência nova grava o nome completo.
3. Recortar de novo o nome Google só na hora do match e continuar gravando 50 no fallback.

**Recomendação: 2.** Produção e os testes V2 já têm nomes cortados. Sem o prefixo, o discover duplica o POI. Gravar 50 de novo contradiz a decisão A.

**Adotado: 2.**

### G. Número da migration com irmãs em paralelo

1. `V47__widen_place_google_text.sql` agora; renumerar antes do merge se outra irmã ocupar V47.
2. Reservar um número alto (ex. V60) para evitar colisão.
3. Esperar as irmãs mergearem antes de numerar.

**Recomendação: 1.** `develop` está em V46; o pedido manda V47 e renumerar antes do merge. Número alto fura a sequência Flyway.

**Adotado: 1.**

## Fora de escopo

- Implementar neste passo; `/speckit.tasks`; `/speckit.implement`.
- Abrir pull request, merge, comentário em issue.
- Issues #80–#90 e #92–#99.
- Reprocessar em massa nomes já truncados em produção (o próximo upsert/fallback pode completar o nome no match; job de backfill fica de fora).
- Alterar o app mobile.

## Próximo passo

Revisão humana do plano. Implementação numa sessão seguinte, com `/speckit.lean-checks` se o fluxo Lean for retomado. `checks.md` desta pasta já lista C1–C12 para `/speckit.verify`.
