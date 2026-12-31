# Busca local-first e reuso de foto (Issue #92)

> Formato: `/speckit.lean-plan` (Problem · Flow · Impact · Relations · Surface · Landing · Criteria).
> Base: GitHub #92 (QA 31/12/2026 contra produção no Render, `develop` @ `6fcf079`). Spec aceita da V2: `specs/67-v2-nearby-local-first/` — o orçamento de foto da página (foto só das linhas da página atual, depois da ordenação e da paginação, dentro do tempo restante) é item aceito e vale para esta busca.
> Branch: `fix/92-search-photo-refetch`. Slug: `specs/92-search-photo-refetch/plan.md`.
> Feedforward: Work Item `ISSUE-92` não existe em `docs/obsidian/Work Items/`. Sessão da Issue #92 não existe. Parent: `ISSUE-54` (busca híbrida, ADR 008/009). Constituição em `.specify/memory/constitution.md` está no template vazio; os gates reais são `.cursor/rules/`.
> Irmãs em paralelo (#80–#99): #94 mexe na paginação de `SearchPlacesService`; #98 fotos faltando em recommendations/discover. Este plano fica mínimo e não reescreve paginação nem esses dois endpoints. #86 (token inválido na busca) e #91 (`varchar(50)` no nome) ficam de fora.

## Problem

Quem sofre: o app mobile e o plano free do Render (512 MB, 0,15 CPU). `POST /v1/places/search` já consulta o banco por nome (`findPlacesByNameContaining`) e só chama o Google quando a página de 20 não enche. Na prática a consulta `"restaurante"` quase nunca casa com o nome gravado (`Outback`, `Madero`, …). A página local fica incompleta, o Text Search roda de novo (~2,5 s) e `GooglePlacesAdapter.textSearch` baixa a foto de lista de **cada** hit via `mapResults` / `processPlaceResult`, mesmo quando o lugar e a foto já estão em `registration.place` / `place_photos`. `saveIfAbsent` ignora linha existente, então o download repetido nem atualiza o cache. A lista devolve `PlaceResponse.photo` em base64: no QA de São Paulo a mediana foi 3,71 s, o máximo 10,8 s e o corpo 1,26 MB; a primeira busca em Gramado levou 19,5 s.

Verdade desejada: com a base local já capaz de encher a página para aquela consulta e coordenada, a busca responde só do banco, sem Text Search e sem novo download de foto. Quando o Google ainda for necessário, o Text Search volta sem fotos; a foto de lista entra só nas linhas da página atual que ainda não têm banner gravado, dentro do orçamento, e fica em `place_photos`. O campo `photo` continua base64 cru, para o app atual.

## Flow

1. Cliente chama `POST /api/registration/v1/places/search?place={termo}&latitude&longitude&nextPageToken` com body opcional `{ "types", "ordination" }`. O QA descreveu um JSON com `query`; o contrato real continua query `place`. Esta issue não muda o binding.
2. `PlaceController` valida `place` / lat / lng (400 se faltar) e chama `SearchPlacesUseCase`.
3. `SearchPlacesService` decodifica o token como hoje (offset + ids já mostrados + token Google). Token inválido continua caindo na primeira página — correção é da #86.
4. Monta o conjunto local:
   - hits de `findPlacesByNameContaining(place)` (reuso);
   - se o **termo da query** `place` resolve para um `google_types` conhecido, une `findNearbyPlacesByCoordinates(lat, lng, 5000)` filtrado por esse tipo (reuso da query nearby, que já filtra publicado / não fundido / não fechado e carrega a foto principal).
   - o body `types` **só filtra** o conjunto; não dispara a união nearby. `Pizza` + `Restaurantes` continua match por nome filtrado, como hoje.
   - dedup da união por `googlePlaceId`.
   - aplica o filtro de tipos do body, raio duro de 5 km e a ordenação atual.
5. Preenche a página a partir do offset. Se a página local tem 20 itens, **não** chama o Google (`textSearch` nem `textSearchWithoutPhotos`).
6. Página incompleta: `GooglePlacesPort.textSearchWithoutPhotos` (método novo com default que delega a `textSearch`, no mesmo padrão de `getNearbyPlacesWithoutPhotos`). O adapter real chama `PlacesApiClient.textSearchQuery` e mapeia com `mapResultsWithoutPhotos` — não usa o client de nearby/fallback. Dedup por `googlePlaceId`. Depois de `saveIfAbsent` (void; `findPlaceByGooglePlaceId` não carrega foto), recarrega os hits Google com `findPlacesByGooglePlaceIds` (já com foto principal e `id`). Hits já gravados reusam a linha e a foto locais. Hits novos persistem **sem** bytes de foto. Mock Mockito de `GooglePlacesPort` **não** executa o default do porto: testes stubam `textSearchWithoutPhotos`.
7. Depois da ordenação e do corte da página: para cada linha da página atual sem banner, reusa a foto já carregada; se faltar e houver `principalPhoto`, `fetchListPhoto` dentro de `voy.places.search.photo-budget-ms` (default 5000) e grava com `savePlacePhoto` só quando `(place_id, photo_reference)` ainda não existe (`savePlacePhoto` é insert cru; a V42 rejeita duplicata). Estouro de orçamento devolve o lugar sem foto; a busca seguinte pode baixar de novo. Sem executor novo e sem `GoogleFallbackService`. Não baixa foto de hit que ficou fora da página.
8. Respostas iguais às de hoje: 200 com `NearbyPlacesResponse`; 204 na primeira busca vazia; 200 `{ places: [], nextPageToken: null }` no fim da paginação; 400 de parâmetro; erros Google já mapeados no advice.

## Impact

**Muda**

- Consulta de categoria (`restaurante`, `cafe`, `hotel`, …) passa a ler do banco os lugares já gravados daquele `google_types` no raio de 5 km, além do match por nome.
- Página local cheia não chama Text Search.
- Text Search da busca deixa de baixar foto de todos os hits.
- Foto de lista da busca: cache em `place_photos`, download só da página atual, orçamento de tempo.
- Hit Google já existente reusa a linha e a foto locais.

**Não muda**

- Path, query `place`/`latitude`/`longitude`/`nextPageToken`, body `types`/`ordination`, envelope `NearbyPlacesResponse` / `PlaceResponse`.
- `photo` continua base64 cru, sem prefixo `data:` e sem API key. Galeria continua fora da lista. Teto 400 px / 150 KB / 200 mil caracteres.
- Raio 5 km, page size 20, ordenações, 204/200 vazio.
- Codificação do token, offset e ordem da página 2 (#94).
- Token inválido ainda vira primeira página (#86).
- `GET /v1/places`, `/discover`, `/recommendations` e o attach de foto do fallback V2 (#98).
- Nearby V1 continua baixando foto no adapter (`getNearbyPlaces` → `mapResults`).
- Schema: V1–V46 intactas. Sem V47.
- App mobile.

## Relations

| Peça | Reuso vs criação |
| --- | --- |
| `SearchPlacesUseCase` / `SearchPlacesService` | **Editar** — união local, skip Google, Text Search sem foto, attach da página |
| `PlaceSearchFilterMapper` | **Editar** — termo de consulta → `google_types` (além do mapa PT do body) |
| `PlaceSearchOrdination`, `GeoCalculator`, `PaginationTokenEncoder` | **Reuso** |
| `PlaceRepository.findPlacesByNameContaining` | **Reuso** |
| `PlaceRepository.findNearbyPlacesByCoordinates` | **Reuso** — já filtra publicado / não fundido / não fechado e carrega foto principal |
| `PlaceRepository.findPlacesByGooglePlaceIds` | **Reuso** — hidratar hit Google já gravado |
| `PlacePersistService.saveIfAbsent` | **Reuso** |
| `PlaceRepository.savePlacePhoto` | **Reuso** — gravar foto de lista depois do attach |
| `GooglePlacesPort.textSearch` | **Reuso** como default de `textSearchWithoutPhotos` |
| `GooglePlacesPort.textSearchWithoutPhotos` | **Criar** default no porto; adapter real usa `mapResultsWithoutPhotos`; mock implementa sem download |
| `GooglePlacesPort.fetchListPhoto` | **Reuso** |
| `GooglePlacesAdapter.mapResultsWithoutPhotos` | **Reuso** |
| `GoogleFallbackService.attachPhotos` | **Não chamar** — ciclo de vida, quota e last-resort são do discover; #98 mexe nesse fluxo |
| `PlaceResponse.bannerPhoto` | **Intocado** |
| `HardExclusionPolicy` na busca | **Não entra** — busca hoje não aplica; mudar isso é outra issue |
| Flyway | **Nenhuma** migration |
| Tabela nova de cache de consulta | **Não criar** |

## Surface

Contrato HTTP igual. Contexto `/api/registration`.

| Método/path | Mudança |
| --- | --- |
| `POST /v1/places/search` | Mesmos query/body/status. Página local cheia deixa de depender do Google. `places[].photo` continua base64. `places[].photos` continua omitido. |

Sem chave i18n nova. Sem propriedade obrigatória nova além de `voy.places.search.photo-budget-ms` (default 5000) em `application.yaml`. Sem segredo novo.

OpenAPI do POST permanece; a descrição pode citar que a foto da lista vem do cache local quando já existe. `ApiDocumentationValidator` / `OpenApiDocsSmokeTest` seguem verdes.

## Landing

Só o que a implementação cria ou edita. Sem código de produção neste passo.

**domain**

- `service/SearchPlacesService.java` — união nome + tipo no raio com dedup; skip Google com página cheia; `textSearchWithoutPhotos`; `saveIfAbsent` e recarga por `findPlacesByGooglePlaceIds`; attach de foto só da página atual com orçamento; persistir foto nova só se a referência ainda não existir
- `service/PlaceSearchFilterMapper.java` — `queryGoogleTypes(place)` com tokens PT/EN (`restaurante`/`restaurantes`/`restaurant` → `restaurant`; `cafe`/`café`/`cafeteria`/`cafeteira` → `cafe`; `hotel`/`hotéis`/`hoteis` → `lodging`; `bar` → `bar`; `vida noturna` → `night_club`; `parque`/`lazer` → `park`; `academia`/`esporte` → `gym`; `museu` → `museum`; `atração`/`atracao`/`entretenimento` → `tourist_attraction`). O mapa do body (`Restaurantes`, `Cafeteiras`, …) permanece o filtro atual. Termo sem token conhecido continua só no match por nome (`Pizza`, `Hard Rock`)
- `ports/GooglePlacesPort.java` — default `textSearchWithoutPhotos`

**infrastructure**

- `agents/adapters/GooglePlacesAdapter.java` — `textSearchWithoutPhotos` chama `textSearchQuery` e `mapResultsWithoutPhotos` (não `getPlacePhotos`, não o client de nearby/fallback)
- `agents/mocks/GooglePlacesAdapterMock.java` — mesmo método, sem download
- `resources/application.yaml` — `voy.places.search.photo-budget-ms`

**application**

- `controller/PlaceController.java` — só se a descrição OpenAPI da busca mudar; mapping de `PlaceResponse` intacto

**docs** (na implementação, não neste plano)

- `docs/changes/2026-12-31-search-photo-refetch.md`

**testes** (Postgres real + Flyway, `IT_DATASOURCE_*` / `PostgresItSupport` ou `NearbyV2PostgresSupport`; H2 e Mockito sozinhos não fecham a issue)

- `SearchPlacesServiceTest` — stub de `findNearbyPlacesByCoordinates` nas buscas de categoria; `"restaurante"` com 20 restaurants locais sem o termo no nome não chama `textSearch` nem `textSearchWithoutPhotos`; página incompleta chama `textSearchWithoutPhotos` e não `textSearch`; hit Google já gravado reusa foto local; `fetchListPhoto` só para linha da página sem banner; hit fora da página não dispara download; foto já presente não dispara download; estouro de `voy.places.search.photo-budget-ms` devolve o lugar sem foto e não falha a lista; Pizza/Hard Rock continuam no match por nome; `Pizza` + body `Restaurantes` não une nearby por tipo; testes atuais que stubam/verificam `textSearch` passam a stubar/verificar `textSearchWithoutPhotos`
- `PlaceSearchFilterMapperTest` (ou o teste atual do mapper) — tokens de categoria (`restaurante`→`restaurant`, `bar`→`bar`, `museu`→`museum`) e termo livre
- `GooglePlacesAdapterTest` / `GooglePlacesAdapterMockTest` — Text Search sem foto chama `textSearchQuery` e não chama `getPlacePhotos`
- `SearchPhotoRefetchHttpPostgresTest` — HTTP + Postgres migrado (`IT_DATASOURCE_*` / `PostgresItSupport` ou `NearbyV2PostgresSupport`): seed de 20 restaurants publicados em São Paulo (`-23.5614, -46.6559`) com `google_types` contendo `restaurant`, foto em `place_photos` e nome sem `"restaurante"`; `POST ...?place=restaurante&latitude=-23.5614&longitude=-46.6559` devolve 200, 20 itens, `photo` base64; `GooglePlacesPort` mockado não recebe `textSearch` nem `textSearchWithoutPhotos` nem `fetchListPhoto`; a segunda chamada idêntica também não; página local com 5 itens chama só `textSearchWithoutPhotos`; Google devolve hit já gravado com foto local e `fetchListPhoto` não roda para esse id; Google devolve mais hits do que cabem na página e `fetchListPhoto` só nas linhas da página sem foto gravada; foto baixada aparece em `place_photos`; segunda persistência da mesma referência não quebra a unique da V42; `photo` sem `key=`
- `SearchPlacesRadiusIntegrationTest` (H2, regressão de raio) e `SearchPlacesServiceTest` atuais continuam verdes depois de atualizar stubs de `textSearch` para `textSearchWithoutPhotos` (Pizza dentro/fora de 5 km; skip quando o nome já enche a página). H2 sozinho não fecha C1, C2, C4 nem C5
- `PlaceResponseTest` — base64 e omissão de URL com API key
- `ArchitectureFitnessTest`, `./mvnw clean verify`

**fora do Landing**

- `GetNearbyPlacesService`, `DiscoverPlacesService`, `GetRecommendedPlacesService`, `GoogleFallbackService`
- Paginação / token da #94 e da #86
- `varchar(50)` da #91
- Troca de `photo` para URL
- App React Native
- Migration V47
- Edição de V1–V46
- Comentário ou javadoc que explique comportamento
- Arquivo com mais de 1000 linhas

## Criteria

1. Com 20 lugares publicados no raio de 5 km cujo `google_types` contém `restaurant`, foto principal já em `place_photos` e nome sem o termo `restaurante`, `POST /v1/places/search?place=restaurante&latitude=-23.5614&longitude=-46.6559` devolve 200 com 20 itens e **não** chama `textSearch`, `textSearchWithoutPhotos` nem `fetchListPhoto`. A união local deduplica por `googlePlaceId`.
2. A segunda chamada idêntica também não chama Google nem baixa foto; `photo` vem do banco.
3. Termo livre (`Pizza`, `Hard Rock`) continua no match por nome; 20 hits de nome no raio pulam o Google, como hoje. Body `types` só filtra; não une nearby por categoria.
4. Página local incompleta chama `textSearchWithoutPhotos` (não o `textSearch` que baixa foto de cada hit). Depois de `saveIfAbsent`, os hits Google voltam por `findPlacesByGooglePlaceIds`. Hits com `googlePlaceId` já gravado reusam a linha, o `id` e a foto locais.
5. Depois da ordenação e da paginação, a busca baixa foto de lista só das linhas da página atual que ainda não têm banner, dentro de `voy.places.search.photo-budget-ms`. Hit fora da página não dispara download. Foto nova é gravada em `place_photos` (único por `(place_id, photo_reference)` da V42); referência já gravada não reinsere. Estouro do orçamento devolve o lugar sem foto e a lista segue 200.
6. `PlaceResponse.photo` permanece base64 cru, sem API key e sem galeria. Esta issue não troca o campo para URL.
7. Raio 5 km, `types`, ordenação, page size 20, 204 vazio e 200 de fim de página permanecem. Token e ordem da página 2 não são reescritos aqui (#94).
8. `/discover`, `/recommendations` e o attach de foto do fallback V2 não mudam (#98). Nearby V1 não muda.
9. Nenhuma migration V1–V46 é editada. Esta issue não adiciona V47.
10. Provas HTTP da issue contra Postgres migrado pelo Flyway. Mockito ou H2 sozinhos não fecham os critérios 1, 2, 4 e 5.
11. Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas.
12. `./mvnw clean verify` verde com `IT_DATASOURCE_*`. `ArchitectureFitnessTest` verde.

## Decisões acordadas

Marlon pediu execução autônoma. Cada ponto abaixo lista as opções, a recomendação adotada e o efeito no Criteria.

### D1. Como a base local reconhece `"restaurante"`

- A. Manter só `name ILIKE '%termo%'`. Não corrige o QA: nomes gravados quase nunca contêm `restaurante`.
- B. União: match por nome **ou**, quando o termo resolve para um `google_types`, lugares desse tipo no raio de 5 km.
- C. Tabela nova de cache `(consulta, geo) → place_id` com TTL.

**Adotada: B.** Sem migration, reusa nearby + `google_types`, e a segunda busca de `restaurante` enche a página com o que o Text Search já gravou. A união sai só do termo da query, não do body `types`. Tokens usam o tipo Google real (`bar`→`bar`, `museu`→`museum`). C duplicaria o catálogo. A deixa o bug intacto.

### D2. Quando pular o Google

- A. Pular só se o match por nome já encher a página (comportamento atual).
- B. Pular quando a união local (D1) encher a página depois do raio, do filtro de tipos e da ordenação.
- C. Nunca chamar Google; busca só no banco.

**Adotada: B.** C quebra o cold start da ADR 008. A não cobre o QA.

### D3. Download de foto no Text Search

- A. Continuar `mapResults` / `processPlaceResult` em todos os hits.
- B. `textSearchWithoutPhotos`; depois de ordenar e paginar, reusar foto gravada e chamar `fetchListPhoto` só nas linhas da página atual sem banner, dentro do orçamento (item aceito da #67).
- C. Nunca baixar foto na busca; lista sai sem `photo` quando o banco não tem bytes.

**Adotada: B.** A é a causa dos ~20 downloads por request. C piora o card. O orçamento default é 5000 ms, propriedade própria, sem alterar `voy.places.fallback.timeout-ms`.

### D4. Formato de `photo` (base64 vs URL)

- A. Manter `photo` como base64 cru. O app prefixa `data:image/png;base64,`.
- B. Passar `photo` a URL. Corpo cai de ~1 MB, mas o app atual quebra.
- C. Manter base64 e acrescentar `photoUrl` aditivo. Compatível, mas o corpo da lista continua grande até o app migrar.

**Adotada: A.** Compatibilidade mobile manda nesta issue. O 1,26 MB cai quando o app aceitar URL, em mudança coordenada fora da #92. B fica recusada aqui. C não reduz o payload agora e aumenta o contrato sem necessidade.

### D5. Onde guardar a foto

- A. Reusar `place_photos` + `savePlacePhoto` + carga da foto principal já usada nas listas.
- B. Cache novo em disco ou tabela.

**Adotada: A.** Disco no Render é efêmero. `place_photos` já existe, com teto de lista e V42.

### D6. Reusar `GoogleFallbackService.attachPhotos`?

- A. Injetar o fallback na busca.
- B. Attach próprio e mínimo em `SearchPlacesService` com `fetchListPhoto` + `savePlacePhoto`.
- C. Extrair um `ListPhotoAttachService` compartilhado e reescrever o fallback.

**Adotada: B.** A acopla a busca à quota/last-resort e colide com a #98. C aumenta o diff em código que outra irmã está alterando. B cabe no teto de 1000 linhas (`SearchPlacesService` hoje tem 272).

### D7. Migration

- A. Sem schema novo.
- B. V47 de cache de consulta ou de URL de foto.

**Adotada: A.** D1 e D5 não pedem coluna nova. V1–V46 não se editam. Se outra irmã publicar V47 antes da implementação, esta issue continua sem migration.

### D8. Sobreposição com #94 e #98

- A. Aproveitar e reescrever paginação da busca e fotos de discover/recommendations.
- B. Diff mínimo em busca/Text Search/foto de lista da busca. Não tocar token, página 2, discover, recommendations nem `GoogleFallbackService`.

**Adotada: B.** As irmãs seguem nas próprias branches. Na integração, `SearchPlacesService` pode exigir merge manual com a #94; este plano não antecipa a correção de ordem da página 2.

### D9. Orçamento e falha de foto

- A. Sem teto; esperar todos os downloads da página.
- B. Orçamento 5000 ms; linha sem foto se o tempo acabar; lugar continua na lista.
- C. Falhar a busca se alguma foto não baixar.

**Adotada: B.** Igual ao item aceito da #67. C transforma foto em erro de lista. Sem thread de download atrasado: a próxima busca tenta de novo.

## Overlap e ordem

- #94: mesmo `SearchPlacesService` e o mesmo token. Esta issue não muda `decodePagination`, offset nem `resultPlaces.sort` além do necessário para o skip do Google e o attach depois da página.
- #98: fotos em `/recommendations` e `/discover`. Não editar esses serviços nem o fallback.
- #86: token inválido na busca. Fora de escopo.
- #91: persistência de nome longo. `saveIfAbsent` permanece; falha de persistência continua logada como hoje.
- #97: registro suspeito em busca `cafe`. Fora de escopo.

## Fora de escopo

- Implementar neste passo; `/speckit.tasks`; `/speckit.implement`.
- Trocar `photo` para URL ou endpoint próprio de bytes.
- Reescrever nearby V1 para `getNearbyPlacesWithoutPhotos`.
- Aplicar `HardExclusionPolicy` na busca.
- Quota diária do Google na busca.
- App mobile, PR, merge, comentário em issue.

## Próximo passo

Implementar o Landing numa sessão nova, lendo este `plan.md` e `checks.md`. Sem código de produção nesta conferência. O autor não declara verify. Sem pull request.
