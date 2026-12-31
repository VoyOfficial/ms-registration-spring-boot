# Paginação da busca: ordem global entre páginas (Issue #94)

> Formato: `/speckit.lean-plan` (Problem · Flow · Impact · Relations · Surface · Landing · Criteria).
> Base: issue #94 (QA 31/12/2026 contra produção, `develop` @6fcf079). Sem comentários na issue. Sem parent no GitHub. Sem Work Item local prévio. Sem sessão anterior desta issue. Parent de produto: busca híbrida da #54 (`specs/54-place-search/`).
> Branch: `fix/94-search-pagination-order`. Slug: `specs/94-search-pagination-order/plan.md`.
> Constituição em `.specify/memory/constitution.md` está no template; os gates reais são `.cursor/rules/`.
> Irmãs em paralelo (#80–#99). #86 (token inválido em `SearchPlacesService.decodePagination`) e #92 (busca rechama Google e fotos) tocam o mesmo serviço. Este plano **não** implementa #86 nem #92. Mudança mínima no fluxo de paginação/ordenação.
> Feedforward: grafo `.graphify/` ausente. Última migration em `develop`: **V46**. Schema novo só em **V47**.

## Problem

Quem sofre: o app mobile e qualquer cliente de `POST /api/registration/v1/places/search`. No QA de Gramado, busca `"restaurante"` com ordenação padrão (`Mais próximo`): a página 1 termina em **2,08 km** e a página 2 começa em **0,05 km**. O mesmo padrão aparece em Vila Madalena (página 1 termina em 3,88 km, página 2 começa em 0,30 km).

Causa no código atual de `SearchPlacesService`:

1. A página 1 pega matches do banco já ordenados, e se a página não enche completa com o Text Search do Google **na ordem do Google**, não na ordem pedida.
2. Só então ordena **aquela página**.
3. A página 2 avança um `offset` no banco (que agora inclui o que o Google persistiu), busca a próxima página do Google, junta o lote novo e ordena **só a página 2**.

O Text Search do Google não vem por distância. Um lugar mais perto (ou mais bem avaliado) pode chegar na segunda página do Google e aparecer no começo da página 2, depois de distâncias maiores na página 1. O `offset` no banco também deixa de ser um cursor da ordem global depois que o catálogo cresce no meio da paginação.

Verdade desejada: a sequência página 1 → página 2 → … é um único ranking da `ordination` pedida. Na ordem padrão, nenhuma distância da página seguinte é menor que a última distância da página anterior. A página 2 continua a ordem da página 1.

## Flow

1. Cliente chama `POST /api/registration/v1/places/search?place={termo}&latitude={lat}&longitude={lng}&nextPageToken={opcional}` com body opcional `{ "types", "ordination" }`. O QA da issue citou `query` no JSON; o contrato real continua query param `place`. Este plano **não** muda o contrato HTTP de entrada.
2. `PlaceController` valida `place`, `latitude`, `longitude` (400 se faltarem ou `place` em branco) e chama `SearchPlacesUseCase`.
3. Sem `nextPageToken` (primeira página da busca):
   - Lê `placeRepository.findPlacesByNameContaining(place)`, aplica filtro de tipos e o raio de 5 km, calcula distância (`GeoCalculator`).
   - Percorre o Text Search do Google **até esgotar o `nextPageToken` do Google ou 3 páginas** (teto de 60 resultados do Text Search). Cada página do Google com token ainda não aceito usa o mesmo retry do nearby (`2 s` + `2 s`). Persiste com `PlacePersistService.saveIfAbsent`. Filtra tipos e 5 km. Deduplica por `googlePlaceId` (o banco ganha no empate de identidade).
   - Mesmo que o banco já tenha 20 matches dentro de 5 km, a primeira página **ainda consulta o Google** nesta busca: um hit do Google a 0,05 km precisa entrar no ranking antes de emitir a página 1. Sem isso a página 2 volta a distâncias menores.
   - Ordena o conjunto combinado com o comparador da `ordination` (já existente) e o desempate da decisão G.
   - Grava o snapshot da ordem (ids na ordem do ranking) em `registration.search_snapshot` com TTL `voy.security.pagination.ttl-seconds` (default 1800).
   - Devolve os primeiros `nearbyPageSize` (default 20) e, se houver mais ids, um `nextPageToken` novo amarrado à busca + chave do snapshot + offset.
4. Com `nextPageToken` válido desta busca: lê o snapshot, fatia o próximo bloco a partir do offset, recarrega os places por id, recalcula `distanceFromUserLocation` para as coordenadas do request, devolve a página. **Não** chama o Google e **não** reordena um lote novo.
5. Respostas que permanecem:
   - Há itens → **200** + `NearbyPlacesResponse`.
   - Zero itens na 1ª busca → **204**.
   - Continuação válida sem itens → **200** `{ places: [], nextPageToken: null }`.
   - Query inválida → **400**.
   - Erros Google → os mesmos status já mapeados (403/422/429/…). Falha do Google no meio da coleta da primeira página falha o request; não devolve página parcial fora de ordem.
6. Token inválido, adulterado ou de outra busca: **este plano não muda o status**. Hoje `decodePagination` engole o erro e devolve a primeira página. A #86 é dona do 400/422. Se a #86 já estiver em `develop` na hora de implementar, preservar o contrato que a #86 tiver deixado.

## Impact

**Muda**

- A ordem da busca passa a ser global entre páginas, para `Mais próximo`, `Mais avaliados` e `Mais comentados`.
- A primeira página de uma busca monta o conjunto combinado (banco + todas as páginas do Text Search até o teto) **antes** de paginar.
- Páginas seguintes da mesma busca lêem o snapshot; não rechamam o Google.
- `mustSkipGoogleWhenDbFillsPage` deixa de valer na primeira página: o Google entra na montagem do ranking. A #92 (não chamar Google / não baixar foto de novo) fica para a branch da #92; páginas 2+ desta busca já não chamam Google.
- Token de continuação da busca passa a carregar chave de snapshot + offset + vínculo da query, no estilo JSON+HMAC do discover/nearby. O encoder antigo com `:` continua para recomendações.
- Tabela nova `registration.search_snapshot` (Flyway **V47**). V1–V46 intactas.

**Não muda**

- Path, query params, body `types`/`ordination`, envelope `NearbyPlacesResponse` / `PlaceResponse`, 204 vazio, raio 5 km, mapa de filtros PT, persistência `saveIfAbsent`.
- Nearby, discover, recommendations, details, login.
- Status de token inválido na busca (fica com a #86).
- Cache de foto, URL de foto no lugar de base64, pular Google quando o banco “parece” cheio (fica com a #92).
- App mobile. Contrato de entrada com campo `query` no body.

**Sobreposição com irmãs**

- `#86`: mesmo `decodePagination`. Esta branch não lança `InvalidPaginationTokenException` na busca. Na implementação, mergear `develop` se a #86 já tiver entrado e não reverter o 400.
- `#92`: mesmo `SearchPlacesService` e `textSearch`. Esta branch pode aumentar chamadas Google **na primeira página** (páginas extras do Text Search + Google mesmo com 20 hits locais) para fechar a ordem. Não implementa cache de foto nem troca base64 por URL. Páginas seguintes da mesma busca não chamam Google.
- `#91` (varchar 50), `#95` (dedup discover), `#82` (ranking nearby): fora deste Landing.

**Ordem de integração**

- Implementar nesta branch a partir de `develop` @6fcf079.
- Antes de qualquer PR futuro: mergear `develop` se #86 ou #92 tiverem entrado; resolver overlap em `SearchPlacesService` / testes da busca; não misturar o escopo delas aqui.
- Esta sessão **não** abre PR.

## Relations

| Peça | Reuso vs criação |
| --- | --- |
| `SearchPlacesUseCase` / `SearchPlacesService` | **Editar** — montar conjunto, ordenar, paginar pelo snapshot |
| `PlaceSearchFilterMapper` / `PlaceSearchOrdination` | **Reuso** |
| `GeoCalculator` / `PlacePersistService.saveIfAbsent` | **Reuso** |
| `PlaceRepository.findPlacesByNameContaining` / `findPlacesByIds` / `findPlacesByGooglePlaceIds` | **Reuso** |
| `GooglePlacesPort.textSearch` | **Reuso** — passar a seguir o `nextPageToken` do Google na primeira página |
| `GetNearbyPlacesService` retry do token Google (`GOOGLE_PAGE_TOKEN_RETRY_DELAYS_MILLIS`) | **Reuso de padrão** — mesmo atraso; não copiar o cursor de nearby (nearby só ordena por distância) |
| `DiscoverSnapshotPort` / `JdbcDiscoverSnapshotAdapter` / `registration.discover_snapshot` | **Reuso de padrão** — snapshot JDBC com TTL e teto; **não** reutilizar a tabela do discover (`last_resort_ids`, ciclo de vida próprio) |
| `DiscoverPaginationToken` / `NearbyPaginationToken` / `PaginationTokenEncoder.mac` | **Reuso de padrão** — JSON + HMAC; criar token próprio da busca |
| `PaginationTokenEncoder.encode/decode` (offset + shown ids + token Google) | **Deixa de ser o cursor da busca**; recomendações continuam nele |
| `SearchSnapshotPort` + `JdbcSearchSnapshotAdapter` + `SearchSnapshot` | **Criar** |
| `SearchPaginationToken` | **Criar** |
| Flyway | **Criar** `V47__search_snapshot.sql` |
| `InvalidPaginationTokenException` na busca | **Não alterar** neste plano (#86) |

Busca de reuso: não há snapshot de search. O bug não se corrige só reordenando a página 2: o conjunto da página 1 precisa incluir candidatos do Google que hoje só aparecem depois.

## Surface

Contrato externo da busca **permanece**.

- **Método/path:** `POST /v1/places/search` (contexto `/api/registration`)
- **Query:** `place` (obrigatório), `latitude`, `longitude` (obrigatórios), `nextPageToken` (opcional)
- **Body:** `{ "types": [...], "ordination": "Mais próximo" | "Mais avaliados" | "Mais comentados" }`
- **200:** `NearbyPlacesResponse` (`places`, `nextPageToken`; alias `nextTokenPage`)
- **204:** primeira página sem resultados
- **400:** query obrigatória ausente
- **i18n:** nenhuma chave nova
- **Auth:** API token se `REQUIRE_API_TOKEN=true`, como hoje

O valor opaco de `nextPageToken` muda de formato. Cliente trata o token como opaco; não há campo novo no JSON.

## Landing

Só o que a implementação cria ou edita. Sem código de produção neste passo.

**domain**

- `service/SearchPlacesService.java` — coleta combinada, ordem global, paginação pelo snapshot; deixa o `offset` no banco e o sort só da página
- `entity/SearchSnapshot.java` — ids ordenados + expiração
- `ports/SearchSnapshotPort.java` — `put` / `get` / purge, no espírito de `DiscoverSnapshotPort`
- `utils/SearchPaginationToken.java` — encode/decode HMAC, vínculo `place` + lat/lng (4 casas) + types + ordination, offset, snapshotKey, expiresAt

**application**

- Nenhum arquivo obrigatório. `PlaceController` só entra se o OpenAPI precisar mencionar que a continuação preserva a ordem; o path e os status atuais ficam.

**infrastructure**

- `repository/relational/JdbcSearchSnapshotAdapter.java` — JDBC como `JdbcDiscoverSnapshotAdapter`
- `db/migration/V47__search_snapshot.sql` — `registration.search_snapshot (id varchar(64) PK, place_ids text NOT NULL, expires_at timestamptz NOT NULL)` + índice em `expires_at`. Sem segredo. Sem editar V1–V46.
- `application.yaml` — só se precisar de teto `voy.places.search.snapshot-max` (default 200, igual ao discover). TTL reusa `voy.security.pagination.ttl-seconds`.

**docs** (na implementação, não neste plano)

- `docs/changes/YYYY-MM-DD-search-pagination-order.md` — bug de ordem entre páginas, snapshot V47, overlap #86/#92

**testes** (Postgres real + Flyway, `PostgresItSupport` / `NearbyV2PostgresSupport` / `IT_DATASOURCE_*`; H2, repositório em memória e Mockito sozinhos **não** fecham os critérios)

- `SearchPlacesServiceTest` — reproduz o bug: Google página 1 com hits mais longe, Google página 2 com hit mais perto; página 1 da busca já traz o mais perto; página 2 não volta a distância menor. Cobre as três ordenações. Token de continuação não chama `textSearch`. Teste antigo `mustSkipGoogleWhenDbFillsPage` passa a esperar a coleta Google na primeira página. `mustTreatInvalidTokenAsFirstPage` permanece enquanto a #86 não entrar.
- `SearchPlacesPaginationIT` (Failsafe, Postgres migrado até V47) — HTTP `POST /v1/places/search` com Google mockado na porta: página 1 termina em distância ≥ cada distância da página 2 na ordem `Mais próximo`; sem `googlePlaceId` repetido; snapshot gravado; continuação após novo contexto Spring no mesmo Postgres ainda respeita a ordem; V47 aplicada e V1–V46 intactas.
- `SearchPlacesRadiusIntegrationTest`, `PlaceSearchControllerTest` — continuam verdes (raio 5 km, 200/204/400).
- `./mvnw clean verify` verde com `IT_DATASOURCE_*`.

**fora do Landing**

- `#86` (`InvalidPaginationTokenException` na busca e em recommendations)
- `#92` (cache de foto, URL no lugar de base64, pular Google em buscas repetidas)
- Nearby / discover / recommendations
- Edição de V1–V46
- Comentário ou javadoc que explique comportamento
- Arquivo com mais de 1000 linhas (`SearchPlacesService` hoje tem 272; `PlaceController` 528)
- Segredo em código ou migration

## Criteria

1. Na ordem padrão (`Mais próximo` / `ordination` ausente), a menor distância da página 2 é **maior ou igual** à maior distância da página 1. O cenário do QA (página 1 termina ~2,08 km e a página 2 começa ~0,05 km) deixa de ocorrer.
2. A concatenação das páginas é exatamente o ranking global da `ordination` pedida sobre o conjunto combinado (banco + Google dentro de 5 km, deduplicado por `googlePlaceId`).
3. `Mais avaliados` e `Mais comentados` também preservam a ordem global entre páginas (rating ou `userRatingsTotal` da página 2 não supera o último item da página 1, com o desempate da decisão G).
4. Um hit do Google mais perto que os matches locais entra na página 1 quando pertence ao topo do ranking, mesmo que o banco já tivesse 20 lugares dentro de 5 km.
5. A continuação com `nextPageToken` válido da mesma busca **não** chama `GooglePlacesPort.textSearch`.
6. A primeira página esgota o Text Search até 3 páginas ou até o Google não devolver token, com retry de token ainda não aceito.
7. Places a mais de 5 km continuam fora, inclusive hits do Google. Filtro `types` e persistência `saveIfAbsent` permanecem.
8. Zero resultados na primeira busca continua **204**. Continuação vazia continua **200** com lista vazia. Query sem `place`/`latitude`/`longitude` continua **400**.
9. Snapshot e ordem sobrevivem a restart da JVM no mesmo Postgres migrado (V47). Token expirado ou snapshot sumido segue a decisão D (hoje: primeira página, até a #86).
10. Token de continuação fica amarrado a `place`, coordenadas (4 casas), `types` e `ordination`. Token de outra busca não continua o ranking anterior.
11. ITs da issue contra Postgres real + Flyway. `./mvnw clean verify` verde. Mockito sozinho não fecha C1/C5/C9.
12. Nenhuma migration V1–V46 é editada. V47 não contém segredo. Esta branch não implementa #86 nem #92.
13. Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas.
14. Nearby, discover e recommendations mantêm o contrato e a paginação atuais.

## Decisões acordadas

Marlon pediu execução autônoma. Cada item lista opções, a recomendação e o valor adotado. Criteria 1–14 assumem estes valores.

### A. Como obter a ordem global

- Opção 1: na primeira página, buscar todas as páginas do Text Search (teto 3), juntar com o banco, ordenar o conjunto, depois paginar.
- Opção 2: merge incremental no estilo nearby (uma página Google por request + pendentes no token). Não garante ordem global: o Google não devolve por distância, então um hit mais perto na página seguinte do Google ainda entra tarde.
- Opção 3: manter o sort só da página atual (estado de hoje; falha o QA).

**Adotado: opção 1.** É a única que cumpre “página 2 continua a ordem da página 1” com Text Search fora de ordem de distância. O teto de 60 resultados do Google limita o custo.

### B. Onde congelar o ranking

- Opção 1: snapshot no Postgres, tabela nova V47, token só com chave + offset (padrão discover).
- Opção 2: lista ordenada de ids dentro do HMAC (sem migration; token cresce com o catálogo; `findPlacesByNameContaining` não tem teto).
- Opção 3: recalcular banco + Google em cada página (ordem instável, rechama Google, piora a #92 nas continuações).

**Adotado: opção 1.** Páginas seguintes ficam estáveis e baratas. Não reutilizar `discover_snapshot`.

### C. Google quando o banco já enche 20 lugares

- Opção 1: na primeira página da busca, consultar o Google mesmo com 20 hits locais, para o ranking global incluir hits mais perto ou mais bem avaliados.
- Opção 2: manter `mustSkipGoogleWhenDbFillsPage` (página 2 pode trazer Google mais perto e reiniciar a distância).
- Opção 3: só chamar Google nas páginas seguintes (é o QA atual).

**Adotado: opção 1.** A #92 pode depois evitar Google em **buscas repetidas** com catálogo já completo; não pode pular o Google na montagem do ranking desta issue.

### D. Token inválido na busca

- Opção 1: não mudar o fallback atual (primeira página); a #86 fecha 400/422.
- Opção 2: lançar `InvalidPaginationTokenException` nesta branch (invade a #86).
- Opção 3: 400 só para o formato novo de token.

**Adotado: opção 1.** Overlap explícito. Se a #86 já estiver em `develop` na implementação, preservar o 400 dela.

### E. Vínculo do token à busca

- Opção 1: amarrar `place`, lat/lng (4 casas), `types` e `ordination`; mismatch tratado como o token inválido de hoje (primeira página), até a #86.
- Opção 2: sem vínculo (token de “restaurante” continuaria em outra query).
- Opção 3: mismatch → 400 nesta branch (antecipa a #86).

**Adotado: opção 1.** Sem vínculo a página 2 pode misturar rankings. O status de erro fica com a #86.

### F. Atraso do `next_page_token` do Google

- Opção 1: retry com os mesmos intervalos do nearby (`2 s`, depois `2 s`).
- Opção 2: sem retry (a 2ª/3ª página do Text Search falha e o ranking fica incompleto).
- Opção 3: sleep fixo de 2 s antes de cada página seguinte, mesmo quando o token já vale.

**Adotado: opção 1.** Reuso do padrão já em produção no nearby.

### G. Desempate

- Opção 1: depois da chave da `ordination`, distância ascendente, depois `place.id`, depois `googlePlaceId`.
- Opção 2: só a chave primária (empates instáveis entre páginas).
- Opção 3: nome em ordem alfabética.

**Adotado: opção 1.** Ordem total estável para o snapshot.

### H. TTL e teto do snapshot

- Opção 1: TTL `voy.security.pagination.ttl-seconds` (1800) e teto 200 snapshots, purge/evict como o discover.
- Opção 2: snapshot sem expiração.
- Opção 3: snapshot só em memória da JVM (some no spin-down do Render).

**Adotado: opção 1.** Postgres 18 + Flyway; sobrevive a restart. Render free tem filesystem efêmero; o snapshot não pode viver em disco local.

### I. Falha do Google no meio da coleta

- Opção 1: falhar o request com o status Google já mapeado; não emitir página parcial fora de ordem.
- Opção 2: devolver só o banco.
- Opção 3: devolver o que já coletou, ordenado pela metade.

**Adotado: opção 1.** Página parcial reabre o bug na continuação.

### J. Identidade no snapshot

- Opção 1: gravar `place.id` depois do `saveIfAbsent`; hit Google sem id persistido fica de fora do snapshot e não entra na página.
- Opção 2: gravar `googlePlaceId` e resolver na leitura.
- Opção 3: gravar o payload inteiro do place no snapshot.

**Adotado: opção 1.** Reusa `findPlacesByIds` como o discover. `saveIfAbsent` já é o caminho da busca.

## Fora de escopo

- Implementar neste passo; `/speckit.tasks`; `/speckit.implement`.
- `#86` e `#92` (e as demais irmãs #80–#99).
- Aceitar `query` no body no lugar do query param `place`.
- Nearby, discover, recommendations.
- Pull request, merge, comentário em issue.

## Próximo passo

`/speckit.lean-checks` numa sessão nova deriva de novo os checks se o plano mudar. Os checks desta sessão estão em `specs/94-search-pagination-order/checks.md` a pedido da execução autônoma. Implementação numa sessão seguinte. Sem pull request.
