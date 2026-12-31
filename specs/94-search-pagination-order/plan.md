# Paginação da busca: ordem global entre páginas (Issue #94)

> Formato: `/speckit.lean-plan` (Problem · Flow · Impact · Relations · Surface · Landing · Criteria).
> Base: issue #94 (QA 31/12/2026 contra produção, `develop` @6fcf079). Sem comentários na issue. Sem parent no GitHub. Sem Work Item local prévio até o lean-plan. Parent de produto: busca híbrida da #54 (`specs/54-place-search/`).
> Branch: `fix/94-search-pagination-order`. Slug: `specs/94-search-pagination-order/plan.md`.
> Constituição em `.specify/memory/constitution.md` está no template; os gates reais são `.cursor/rules/`.
> Irmãs em paralelo (#80–#99). #86 (token inválido) e #92 (pular Google com página local cheia + fotos) tocam o mesmo serviço. Planos irmãos já fechados vencem no overlap: este plano **não** força Google quando a página local enche (#92) e **não** mantém o fallback de token inválido (#86). Mudança mínima no fluxo de paginação/ordenação.
> Feedforward: grafo `.graphify/` ausente. Última migration em `develop`: **V46**. Schema novo na próxima versão livre (**V47** se ainda estiver livre no merge).
> Lean-checks independente em `8e28135`: o diagnóstico do bug confere com o código em `6fcf079`. Os ajustes abaixo fecham o overlap com #86/#92 e o orçamento de latência/custo. Sem código de produção nesta revisão.

## Problem

Quem sofre: o app mobile e qualquer cliente de `POST /api/registration/v1/places/search`. No QA de Gramado, busca `"restaurante"` com ordenação padrão (`Mais próximo`): a página 1 termina em **2,08 km** e a página 2 começa em **0,05 km**. O mesmo padrão aparece em Vila Madalena (página 1 termina em 3,88 km, página 2 começa em 0,30 km).

Causa no código atual de `SearchPlacesService`:

1. A página 1 pega matches do banco já ordenados, e se a página não enche completa com o Text Search do Google **na ordem do Google**, não na ordem pedida.
2. Só então ordena **aquela página**.
3. A página 2 avança um `offset` no banco (que agora inclui o que o Google persistiu), busca a próxima página do Google, junta o lote novo e ordena **só a página 2**.

O Text Search do Google não vem por distância. Um lugar mais perto (ou mais bem avaliado) pode chegar na segunda página do Google e aparecer no começo da página 2, depois de distâncias maiores na página 1. O `offset` no banco também deixa de ser um cursor da ordem global depois que o catálogo cresce no meio da paginação.

Verdade desejada: a sequência página 1 → página 2 → … é um único ranking da `ordination` pedida sobre o conjunto que a **primeira página coletou**. Na ordem padrão, nenhuma distância da página seguinte é menor que a última distância da página anterior. A página 2 continua a ordem da página 1.

## Flow

1. Cliente chama `POST /api/registration/v1/places/search?place={termo}&latitude={lat}&longitude={lng}&nextPageToken={opcional}` com body opcional `{ "types", "ordination" }`. O QA da issue citou `query` no JSON; o contrato real continua query param `place`. Este plano **não** muda o contrato HTTP de entrada.
2. `PlaceController` valida `place`, `latitude`, `longitude` (400 se faltarem ou `place` em branco) e chama `SearchPlacesUseCase`.
3. Token nulo, vazio ou em branco (`isBlank()`, inclusive `" "`): primeira página. Token presente e inválido, adulterado, de outra busca, expirado, ou com snapshot sumido: `InvalidPaginationTokenException` → **400** `error.places.pagination.token.invalid` (mesmo contrato da #86). Sem busca no banco e sem Google.
4. Primeira página da busca — montar o conjunto local:
   - Hits de `placeRepository.findPlacesByNameContaining(place)`, filtro de tipos do body, raio de 5 km, distância (`GeoCalculator`).
   - Se a #92 já estiver nesta branch ou em `develop`, a página local é a união da #92: match por nome ∪ nearby do `google_types` resolvido pelo **termo da query** (`findNearbyPlacesByCoordinates` no raio de 5 km). Body `types` só filtra. Esta issue **não** implementa o mapa de categoria da #92; no merge, o skip e o ranking usam o conjunto local que a #92 deixar.
   - Dedup por `googlePlaceId` (o banco ganha no empate de identidade).
5. Google na primeira página:
   - Se o conjunto local elegível já tem **pelo menos** `nearbyPageSize` (default 20) lugares, **não** chama Text Search. O ranking congelado usa só o que essa coleta local trouxe. `mustSkipGoogleWhenDbFillsPage` permanece; depois da #92 o mesmo skip vale para a união local cheia.
   - Se o conjunto local **não** enche a página, percorre o Text Search **até esgotar o `nextPageToken` do Google ou 3 páginas** (teto de 60 resultados). A primeira tentativa de cada página seguinte é imediata; token ainda não aceito usa o retry do nearby (`2 s` + `2 s`). Sem sleep fixo antes da primeira tentativa. Persiste com `PlacePersistService.saveIfAbsent`. Filtra tipos e 5 km. Deduplica por `googlePlaceId`.
   - A coleta do ranking **não** baixa foto de lista de cada hit das páginas Google. Se `textSearchWithoutPhotos` já existir (#92), reusar. Se ainda não existir, esta issue não pode chamar três vezes o `textSearch` que hoje dispara `mapResults` / `getPlacePhotos`. Foto da página devolvida permanece o comportamento atual até a #92.
6. Ordena o conjunto combinado (local, mais Google só se a página local não encheu) com o comparador da `ordination` e o desempate da decisão G.
7. Se o ranking tem mais ids do que uma página, grava o snapshot da ordem em `registration.search_snapshot` com TTL `voy.security.pagination.ttl-seconds` (default 1800). Só emite `nextPageToken` depois do `put` gravar a chave. Devolve os primeiros `nearbyPageSize` ids.
8. Com `nextPageToken` válido desta busca: lê o snapshot, fatia o próximo bloco a partir do offset, recarrega os places por id (`findPlacesByIds` **não** preserva ordem — reordenar pelo snapshot), recalcula `distanceFromUserLocation` para as coordenadas do request, devolve a página. **Não** chama o Google e **não** reordena um lote novo.
9. Respostas:
   - Há itens → **200** + `NearbyPlacesResponse`.
   - Zero itens na 1ª busca → **204**.
   - Continuação válida sem itens → **200** `{ places: [], nextPageToken: null }`.
   - Query inválida → **400**.
   - Token presente inválido/expirado/snapshot sumido/vínculo diferente → **400** `error.places.pagination.token.invalid`.
   - Erros Google → os mesmos status já mapeados (403/422/429/…). Falha do Google no meio da coleta da primeira página falha o request; não devolve página parcial fora de ordem.

## Impact

**Muda**

- A ordem da busca passa a ser global entre páginas, para `Mais próximo`, `Mais avaliados` e `Mais comentados`, sobre o conjunto que a primeira página coletou.
- A primeira página monta o conjunto (local, e Google só se a página local não encher) **antes** de paginar.
- Páginas seguintes da mesma busca lêem o snapshot; não rechamam o Google.
- Página local cheia continua pulando o Google, alinhado à #92.
- Token de continuação da busca passa a carregar chave de snapshot + offset + vínculo da query + expiração, no estilo JSON+HMAC do discover/nearby. O encoder antigo com `:` continua para recomendações.
- Token presente inválido, adulterado, expirado ou de snapshot sumido na busca passa a **400**, alinhado à #86. Token em branco continua primeira página.
- Tabela nova `registration.search_snapshot` (Flyway na próxima versão livre; **V47** se ninguém tiver tomado o número). V1–V46 intactas.

**Não muda**

- Path, query params, body `types`/`ordination`, envelope `NearbyPlacesResponse` / `PlaceResponse`, 204 vazio, raio 5 km, mapa de filtros PT do body, persistência `saveIfAbsent`.
- Nearby, discover, recommendations, details, login.
- União nearby por categoria, `textSearchWithoutPhotos` como método novo, cache de foto, URL de foto, orçamento `photo-budget-ms` (ficam com a #92).
- 400 de token inválido em **recomendações** (fica com a #86).
- App mobile. Contrato de entrada com campo `query` no body.

**Sobreposição com irmãs**

- `#86`: mesmo `decodePagination`. Esta branch aplica **400** na busca para token inválido/expirado/snapshot, reusando `InvalidPaginationTokenException` e `InvalidPaginationTokenAdvice`. Não altera `GetRecommendedPlacesService`. No merge, não reverter o 400 da #86; o token novo da busca (HMAC + snapshot + TTL) também responde 400 quando falha.
- `#92`: mesmo `SearchPlacesService` e `textSearch`. Esta branch **não** chama Google quando a página local enche. Google extra (até 3 páginas, sem foto de ranking) só entra se a página local não encher. Não implementa união por categoria, cache de foto nem troca base64 por URL. Páginas seguintes da mesma busca não chamam Google.
- `#91` (varchar 50), `#95` (dedup discover), `#82` (ranking nearby): fora deste Landing.

**Ordem de integração**

- Implementar nesta branch a partir de `develop` @6fcf079.
- Antes de qualquer PR futuro: mergear `develop` se #86 ou #92 tiverem entrado; resolver overlap em `SearchPlacesService` / testes da busca; se V47 já existir, gravar a migration no próximo número livre; não misturar o escopo delas aqui.
- Esta sessão **não** abre PR.

## Relations

| Peça | Reuso vs criação |
| --- | --- |
| `SearchPlacesUseCase` / `SearchPlacesService` | **Editar** — montar conjunto, pular Google se a página local encher, ordenar, paginar pelo snapshot, 400 no token inválido |
| `PlaceSearchFilterMapper` / `PlaceSearchOrdination` | **Reuso** |
| `GeoCalculator` / `PlacePersistService.saveIfAbsent` | **Reuso** |
| `PlaceRepository.findPlacesByNameContaining` / `findPlacesByIds` / `findPlacesByGooglePlaceIds` | **Reuso** — `findPlacesByIds` exige reordenar pelo snapshot |
| `PlaceRepository.findNearbyPlacesByCoordinates` | **Reuso só se a #92 já tiver unido a página local**; esta issue não introduz a união |
| `GooglePlacesPort.textSearch` | **Reuso** — seguir o `nextPageToken` só quando a página local não encher |
| `GooglePlacesPort.textSearchWithoutPhotos` | **Reuso se a #92 já tiver criado**; senão a coleta do ranking não pode baixar foto de cada hit |
| `GetNearbyPlacesService` retry do token Google (`GOOGLE_PAGE_TOKEN_RETRY_DELAYS_MILLIS`) | **Reuso de padrão** — mesmo atraso; primeira tentativa imediata |
| `DiscoverSnapshotPort` / `JdbcDiscoverSnapshotAdapter` / `registration.discover_snapshot` | **Reuso de padrão** — snapshot JDBC com TTL, purge no `put`, teto e advisory lock; **não** reutilizar a tabela do discover |
| `DiscoverPaginationToken` / `NearbyPaginationToken` / `PaginationTokenEncoder.mac` | **Reuso de padrão** — JSON + HMAC; criar token próprio da busca |
| `InvalidPaginationTokenException` / `InvalidPaginationTokenAdvice` | **Reuso** — 400 + `error.places.pagination.token.invalid` na busca |
| `PaginationTokenEncoder.encode/decode` (offset + shown ids + token Google) | **Deixa de ser o cursor da busca**; recomendações continuam nele |
| `SearchSnapshotPort` + `JdbcSearchSnapshotAdapter` + `SearchSnapshot` | **Criar** |
| `SearchPaginationToken` | **Criar** |
| Flyway | **Criar** `V47__search_snapshot.sql` (ou o próximo número livre no merge) |

Busca de reuso: não há snapshot de search. O bug não se corrige só reordenando a página 2: quando o Google entra, o conjunto da página 1 precisa incluir os candidatos coletados antes de emitir a página.

## Surface

Contrato externo da busca **permanece**, com o 400 de token alinhado ao nearby/#86.

- **Método/path:** `POST /v1/places/search` (contexto `/api/registration`)
- **Query:** `place` (obrigatório), `latitude`, `longitude` (obrigatórios), `nextPageToken` (opcional)
- **Body:** `{ "types": [...], "ordination": "Mais próximo" | "Mais avaliados" | "Mais comentados" }`
- **200:** `NearbyPlacesResponse` (`places`, `nextPageToken`; alias `nextTokenPage`)
- **204:** primeira página sem resultados
- **400:** query obrigatória ausente; `nextPageToken` presente e inválido/expirado (`DefaultResponse`, `error.places.pagination.token.invalid`)
- **i18n:** nenhuma chave nova; reusa `error.places.pagination.token.invalid`
- **Auth:** API token se `REQUIRE_API_TOKEN=true`, como hoje

O valor opaco de `nextPageToken` muda de formato. Cliente trata o token como opaco; não há campo novo no JSON. OpenAPI do 400 da busca acrescenta `error.places.pagination.token.invalid` e conserva a descrição atual de query params obrigatórios.

## Landing

Só o que a implementação cria ou edita. Sem código de produção neste passo.

**domain**

- `service/SearchPlacesService.java` — coleta local, skip Google se a página local encher, coleta Google até 3 páginas só se faltar, ordem global, paginação pelo snapshot, 400 em token inválido/expirado; deixa o `offset` no banco e o sort só da página
- `entity/SearchSnapshot.java` — ids ordenados + expiração
- `ports/SearchSnapshotPort.java` — `put` / `get` / purge, no espírito de `DiscoverSnapshotPort`
- `utils/SearchPaginationToken.java` — encode/decode HMAC, vínculo `place` + lat/lng (4 casas) + types + ordination, offset, snapshotKey, expiresAt
- `exception/InvalidPaginationTokenException.java` — **reuso**, sem tipo novo

**application**

- `controller/PlaceController.java` — OpenAPI 400 da busca cita `error.places.pagination.token.invalid`; path e mapping de `PlaceResponse` ficam

**infrastructure**

- `repository/relational/JdbcSearchSnapshotAdapter.java` — JDBC como `JdbcDiscoverSnapshotAdapter`: advisory lock próprio (não `670041`), purge de expirados no `put` pelo índice `expires_at`, evict do mais antigo no teto. Sem `@Scheduled`.
- `db/migration/V47__search_snapshot.sql` — `registration.search_snapshot (id varchar(64) PK, place_ids text NOT NULL, expires_at timestamptz NOT NULL)` + índice em `expires_at`. Sem segredo. Sem editar V1–V46. Se V47 já existir no merge, o arquivo usa o próximo número livre.
- `application.yaml` — só se precisar de teto `voy.places.search.snapshot-max` (default 200, igual ao discover). TTL reusa `voy.security.pagination.ttl-seconds`.
- Adapter Google — só o mínimo para a coleta do ranking não baixar foto de cada hit, se a #92 ainda não tiver `textSearchWithoutPhotos`. Sem cache de foto e sem orçamento novo.

**docs** (na implementação, não neste plano)

- `docs/changes/YYYY-MM-DD-search-pagination-order.md` — bug de ordem entre páginas, snapshot, skip Google alinhado à #92, 400 alinhado à #86

**testes** (Postgres real + Flyway, `PostgresItSupport` / `NearbyV2PostgresSupport` / `IT_DATASOURCE_*`; H2, repositório em memória e Mockito sozinhos **não** fecham os critérios)

- `SearchPlacesServiceTest` — reproduz o bug: página local incompleta, Google página 1 com hits mais longe, Google página 2 com hit mais perto; página 1 da busca já traz o mais perto; página 2 não volta a distância menor. Cobre as três ordenações. Token de continuação não chama `textSearch`. `mustSkipGoogleWhenDbFillsPage` **permanece** (página local cheia não chama Google). Página local incompleta ainda pode colocar hit Google mais perto na página 1. `mustTreatInvalidTokenAsFirstPage` passa a esperar `InvalidPaginationTokenException`. Token em branco continua primeira página. Retry do token Google: primeira tentativa imediata.
- `SearchPlacesPaginationIT` (Failsafe, Postgres migrado até a migration do snapshot) — HTTP `POST /v1/places/search` com Google mockado na porta: página 1 termina em distância ≥ cada distância da página 2 na ordem `Mais próximo`; sem `googlePlaceId` repetido; snapshot gravado quando há página 2; continuação após novo contexto Spring no mesmo Postgres ainda respeita a ordem; token inválido/expirado/snapshot sumido → 400 sem chamar Google; V1–V46 intactas.
- `SearchPlacesRadiusIntegrationTest`, `PlaceSearchControllerTest` — continuam verdes (raio 5 km, 200/204/400 de parâmetro). `PlaceSearchControllerTest` usa H2 e não fecha token/snapshot.
- `OpenApiDocsSmokeTest` — 400 da busca cita `error.places.pagination.token.invalid`.
- `./mvnw clean verify` verde com `IT_DATASOURCE_*`.
- Gate 2 Places: o diff mexe em `SearchPlacesService`; a implementação roda `RUN_PLACES_LIVE_IT=true ./scripts/run-places-live-it.sh`.

**fora do Landing**

- `#86` em recomendações (`GetRecommendedPlacesService.decodeOffset`)
- `#92` (união por categoria, cache de foto, URL no lugar de base64, `photo-budget-ms`)
- Nearby / discover / recommendations
- Edição de V1–V46
- Job agendado de limpeza de snapshot
- Comentário ou javadoc que explique comportamento
- Arquivo com mais de 1000 linhas (`SearchPlacesService` hoje tem 272; `PlaceController` 528; `SearchPlacesServiceTest` 431)
- Segredo em código ou migration

## Criteria

1. Na ordem padrão (`Mais próximo` / `ordination` ausente), a menor distância da página 2 é **maior ou igual** à maior distância da página 1. O cenário do QA (página 1 termina ~2,08 km e a página 2 começa ~0,05 km) deixa de ocorrer.
2. A concatenação das páginas é exatamente o ranking global da `ordination` pedida sobre o conjunto **coletado na primeira página** (local dentro de 5 km; mais Google dentro de 5 km só quando a página local não encheu), deduplicado por `googlePlaceId`.
3. `Mais avaliados` e `Mais comentados` também preservam a ordem global entre páginas (rating ou `userRatingsTotal` da página 2 não supera o último item da página 1, com o desempate da decisão G).
4. Página local com pelo menos 20 lugares elegíveis **não** chama Google na primeira página; o ranking congelado é o conjunto local coletado. Página local incompleta ainda consulta o Google, e um hit Google mais perto pode entrar na página 1.
5. A continuação com `nextPageToken` válido da mesma busca **não** chama `GooglePlacesPort.textSearch` (nem `textSearchWithoutPhotos`).
6. Quando a página local não enche, a primeira página esgota o Text Search até 3 páginas ou até o Google não devolver token. Retry de token ainda não aceito: primeira tentativa imediata, depois `2 s` + `2 s`. No máximo 3 Text Search por busca nova; continuações somam 0.
7. Places a mais de 5 km continuam fora, inclusive hits do Google. Filtro `types` e persistência `saveIfAbsent` permanecem.
8. Zero resultados na primeira busca continua **204**. Continuação vazia continua **200** com lista vazia. Query sem `place`/`latitude`/`longitude` continua **400**. Token omitido, vazio ou em branco (`isBlank()`) continua primeira página.
9. Snapshot e ordem sobrevivem a restart da JVM no mesmo Postgres migrado. Token expirado, snapshot sumido, token adulterado ou de outra busca responde **400** `error.places.pagination.token.invalid` e não chama Google.
10. Token de continuação fica amarrado a `place`, coordenadas (4 casas), `types` e `ordination`. Token de outra busca responde **400**, não continua o ranking anterior e não vira primeira página.
11. ITs da issue contra Postgres real + Flyway. `./mvnw clean verify` verde. Mockito sozinho não fecha C1/C5/C9.
12. Nenhuma migration V1–V46 é editada. A migration do snapshot não contém segredo e usa V47 ou o próximo número livre no merge. Esta branch não implementa a união/fotos da #92 nem o 400 de recomendações da #86.
13. Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas.
14. Nearby, discover e recommendations mantêm o contrato e a paginação atuais.
15. Snapshot: TTL 1800 s, teto 200, purge/evict no `put` pelo índice `expires_at`, sem job agendado. Cabe no Render free (serviço 512 MB / 0,15 CPU; Postgres do blueprint). Coleta de até 3 páginas Google só ocorre com página local incompleta, sem download de foto de ranking, e o retry de token fica no máximo em 8 s de espera (`2×(2 s+2 s)`).
16. OpenAPI do 400 da busca cita `error.places.pagination.token.invalid`. Gate 2 Places live IT verde na implementação.

## Decisões acordadas

Marlon pediu execução autônoma. Cada item lista opções, a recomendação e o valor adotado. Criteria 1–16 assumem estes valores. Lean-checks independente em 31/12/2026 realinhou C, D, E e acrescentou K–M.

### A. Como obter a ordem global

- Opção 1: na primeira página, se o Google for necessário, buscar todas as páginas do Text Search (teto 3), juntar com o banco, ordenar o conjunto, depois paginar.
- Opção 2: merge incremental no estilo nearby (uma página Google por request + pendentes no token). Não garante ordem global: o Google não devolve por distância, então um hit mais perto na página seguinte do Google ainda entra tarde.
- Opção 3: manter o sort só da página atual (estado de hoje; falha o QA).

**Adotado: opção 1**, só quando a página local não enche. É a única que cumpre “página 2 continua a ordem da página 1” com Text Search fora de ordem de distância. O teto de 60 resultados do Google limita o custo.

### B. Onde congelar o ranking

- Opção 1: snapshot no Postgres, tabela nova, token só com chave + offset (padrão discover).
- Opção 2: lista ordenada de ids dentro do HMAC (sem migration; token cresce com o catálogo; `findPlacesByNameContaining` não tem teto).
- Opção 3: recalcular banco + Google em cada página (ordem instável, rechama Google, piora a #92 nas continuações).

**Adotado: opção 1.** Páginas seguintes ficam estáveis e baratas. Não reutilizar `discover_snapshot`. Snapshot só é gravado quando há mais ids do que uma página.

### C. Google quando a página local já enche 20 lugares

- Opção 1: na primeira página da busca, consultar o Google mesmo com 20 hits locais, para o ranking global incluir hits mais perto ou mais bem avaliados.
- Opção 2: pular o Google quando a página local enche (comportamento atual de `mustSkipGoogleWhenDbFillsPage`; a #92 estende a página local para nome ∪ categoria nearby do termo). O ranking congelado usa só o que a primeira página coletou.
- Opção 3: só chamar Google nas páginas seguintes (é o QA atual).

**Adotado: opção 2.** A #92 já decidiu pular Text Search com página local cheia; esse plano vence. Forçar Google com 20 hits locais contradiz a #92, gasta quota e no Render free ainda baixa foto de cada hit no `textSearch` atual. Sem Google, a página 2 continua o ranking local congelado — o QA de `"restaurante"` some quando a #92 enche a página pela categoria, e some também quando o nome já enchia 20. Hit Google mais perto só entra no ranking se a página local **não** encheu e o Google foi chamado.

### D. Token inválido na busca

- Opção 1: não mudar o fallback atual (primeira página); a #86 fecha 400/422.
- Opção 2: token presente e inválido, adulterado, expirado ou com snapshot sumido → `InvalidPaginationTokenException` → **400** `error.places.pagination.token.invalid`. Token `isBlank()` continua primeira página.
- Opção 3: 400 só para o formato novo de token.

**Adotado: opção 2.** A #86 já fechou 400 na busca para token inválido/adulterado; token em branco é primeira página. Snapshot expirado ou sumido é o mesmo caso de “invalid or expired” da chave i18n. Manter o fallback reabriria o 200 com primeira página que a #86 remove. Esta branch não mexe em recomendações.

### E. Vínculo do token à busca

- Opção 1: amarrar `place`, lat/lng (4 casas), `types` e `ordination`; mismatch → **400**, igual ao token inválido.
- Opção 2: sem vínculo (token de “restaurante” continuaria em outra query).
- Opção 3: mismatch cai na primeira página.

**Adotado: opção 1.** Sem vínculo a página 2 pode misturar rankings. Com a decisão D, mismatch não pode voltar a primeira página.

### F. Atraso do `next_page_token` do Google

- Opção 1: primeira tentativa imediata; se o token ainda não vale, retry com os mesmos intervalos do nearby (`2 s`, depois `2 s`).
- Opção 2: sem retry (a 2ª/3ª página do Text Search falha e o ranking fica incompleto).
- Opção 3: sleep fixo de 2 s antes de cada página seguinte, mesmo quando o token já vale.

**Adotado: opção 1.** Reuso do padrão já em produção no nearby. Duas páginas seguintes × até 4 s = no máximo 8 s de espera, só quando o Google é chamado.

### G. Desempate

- Opção 1: depois da chave da `ordination`, distância ascendente, depois `place.id`, depois `googlePlaceId`.
- Opção 2: só a chave primária (empates instáveis entre páginas).
- Opção 3: nome em ordem alfabética.

**Adotado: opção 1.** Ordem total estável para o snapshot.

### H. TTL e teto do snapshot

- Opção 1: TTL `voy.security.pagination.ttl-seconds` (1800) e teto 200 snapshots, purge/evict no `put` como o discover, índice em `expires_at`, sem `@Scheduled`.
- Opção 2: snapshot sem expiração.
- Opção 3: snapshot só em memória da JVM (some no spin-down do Render).
- Opção 4: job agendado de limpeza.

**Adotado: opção 1.** Postgres + Flyway; sobrevive a restart e a spin-down. Render free tem filesystem efêmero; o snapshot não pode viver em disco local. 200 linhas com lista de ids é irrelevante perto de 512 MB / 0,15 CPU. Purge no `put` evita acordar o serviço free. Sem job.

### I. Falha do Google no meio da coleta

- Opção 1: falhar o request com o status Google já mapeado; não emitir página parcial fora de ordem.
- Opção 2: devolver só o banco.
- Opção 3: devolver o que já coletou, ordenado pela metade.

**Adotado: opção 1.** Página parcial reabre o bug na continuação.

### J. Identidade no snapshot

- Opção 1: gravar `place.id` depois do `saveIfAbsent`; hit Google sem id persistido fica de fora do snapshot e não entra na página.
- Opção 2: gravar `googlePlaceId` e resolver na leitura.
- Opção 3: gravar o payload inteiro do place no snapshot.

**Adotado: opção 1.** Reusa `findPlacesByIds`. A leitura reordena pelo snapshot porque `findAllById` não preserva ordem. `saveIfAbsent` já é o caminho da busca.

### K. Latência e custo de até 3 páginas Google

- Opção 1: sempre 3 páginas com o `textSearch` atual (foto de cada hit). QA da #92 já viu 19,5 s numa página com fotos; 3× isso estoura o cliente (`RenderPlacesSmokeIT` corta em 35 s) e triplica download no 0,15 CPU.
- Opção 2: Google só se a página local não encher; no máximo 3 Text Search; coleta do ranking sem foto de cada hit; retry de token no máximo 8 s; continuações sem Google.
- Opção 3: uma única página Google (ranking incompleto; reabre o QA quando o Google entra).

**Adotado: opção 2.** Custo Google de uma busca nova fica ≤ 3 Text Search — o mesmo teto de quem hoje pagina 3 vezes e chama Google em cada página incompleta. Página local cheia custa 0. Cliente mobile não espera foto de 60 hits para ordenar.

### L. Número da migration

- Opção 1: V47 agora; no merge, se V47 já existir, renumerar para o próximo livre **antes** do merge. Nunca editar migration aplicada.
- Opção 2: reservar V47 mesmo se outra irmã publicar primeiro.

**Adotado: opção 1.** `develop` está em V46. #86 e #92 não adicionam migration. Outra irmã ainda pode tomar V47.

### M. Snapshot ausente depois do teto

- Opção 1: `put` com purge/evict; só emitir `nextPageToken` se a chave foi gravada. Sem chave, devolver a primeira página sem token em vez de um token que 400.
- Opção 2: emitir token mesmo sem snapshot.

**Adotado: opção 1.** Igual ao discover: continuação exige snapshot legível.

## Fora de escopo

- Implementar neste passo; `/speckit.tasks`; `/speckit.implement`.
- União por categoria, cache/orçamento de foto e `textSearchWithoutPhotos` como entrega da #92.
- 400 de token inválido em recomendações (#86).
- Aceitar `query` no body no lugar do query param `place`.
- Nearby, discover, recommendations.
- Pull request, merge, comentário em issue.

## Próximo passo

Implementar o Landing numa sessão nova, lendo este `plan.md` e `checks.md`. Sem código de produção nesta conferência. O autor não declara verify. Sem pull request.
