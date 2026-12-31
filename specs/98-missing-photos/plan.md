# Lugares sem foto nas recomendações e no discover (Issue #98)

> Formato: `/speckit.lean-plan` (Problem · Flow · Impact · Relations · Surface · Landing · Criteria).
> Base: issue #98 (QA de 31/12/2026 contra produção no Render, `develop` @ `6fcf079`) + spec aceita `specs/67-v2-nearby-local-first/` (orçamento de foto da página atual). Sem comentários na issue. Sem Work Item `ISSUE-98`. Sem sessão anterior desta issue. Sem parent.
> Branch: `fix/98-missing-photos`. Slug: `specs/98-missing-photos/plan.md`.
> Constituição em `.specify/memory/constitution.md` está no template vazio; os gates reais são `.cursor/rules/`.
> Irmãs em paralelo (#80–#99). Overlap explícito com #92 (busca: refetch de foto / base64 vs URL) e #84 (detalhe do lugar). Este plano fica mínimo e não implementa essas duas.

## Problem

Quem sofre: o app mobile nas listas de Gramado/Canela. No QA, `GET /api/registration/v1/places/recommendations?latitude=-29.3746&longitude=-50.8764` devolveu **11 de 11** lugares sem `photo`. `GET /api/registration/v1/places/discover?latitude=-29.3657&longitude=-50.8115` devolveu **11 de 60** sem `photo`.

Causa no código em `6fcf079`:

- O seed V21 grava os 11 patrocinados de lançamento com `principal_photo = ''` e sem linha em `place_photos`. A #96 já aponta o id de teste `ChIJSpaceAdvCanelaTest01` nesse seed.
- `GetRecommendedPlacesService` só lê o banco (`findPlacesWithinBoundingBox` → `toListWithPrincipalPhoto`). Sem bytes gravados, `PlaceResponse.photo` sai nulo. A lista de recomendações nunca chama o Google.
- `PlacePersistService.saveIfAbsent` retorna cedo quando o `google_place_id` já existe. Nearby V1 e search baixam a foto, mas o seed já gravado descarta esses bytes.
- `DiscoverPlacesService` só chama `GoogleFallbackService.attachPhotos` nas linhas `lastResort` da página atual. Linha da base própria ou do seed, já no banco e sem foto, sai sem banner. O orçamento aceito da #67 (foto só da página atual, depois de ordenar e paginar, dentro do tempo restante) continua válido e passa a cobrir qualquer linha da página sem banner, não só o último recurso.
- `getPlaceDetailsWithoutPhotos` hoje não copia a `photo_reference`. Sem referência, `fetchListPhoto` não tem o que baixar.

Verdade desejada: cada lugar da página atual de recomendações e de discover que tenha foto principal gravável sai com `photo` em base64 (teto já existente: 150000 bytes / 200000 caracteres, largura de lista 400). A foto é persistida em `place_photos` e a referência em `place.principal_photo`. Pedido seguinte serve o banco. Falha, timeout, quota ou lugar sem foto no Google **não** derruba a lista (200). Google só enriquece lugar já listado; não descobre lugar novo. Sem URL no lugar do base64 nesta entrega (#92). Sem mudar `GET /v1/places/{placeId}` (#84).

## Flow

1. Cliente chama `GET /api/registration/v1/places/recommendations` ou `GET /api/registration/v1/places/discover` com o token de API quando `REQUIRE_API_TOKEN=true`. Contrato HTTP, 200/204/400/404/422, paginação e exclusões duras permanecem.
2. O serviço da lista monta a página como hoje (recomendações: patrocinados ativos, seed V2.1 só se a flag estiver ligada; discover: base própria, fallback Google só se a página não encher).
3. Depois de ordenar e paginar, `ListPhotoFillService.fill(page, coordinates, budgetMs)` percorre só as linhas da página atual:
   - Banner já gravado e dentro do teto → devolve como está. Sem Google.
   - Sem banner e `principal_photo` preenchido → `GooglePlacesPort.fetchListPhoto` (lista, 400 px).
   - Sem banner e `principal_photo` vazio, com `google_place_id` → Details **sem baixar a galeria**, copia a primeira `photo_reference` para `place.principal_photo`, depois `fetchListPhoto`.
   - Sem `google_place_id` → não chama o Google (lugar OSM/FSQ/Cadastur/curador sem vínculo). Segue sem foto.
4. Destino resolvido pelas coordenadas do pedido (`DestinationResolver`). Sem destino, sem quota ou `tryConsume` falso → pula o Google daquela linha e segue. Cada Details e cada Photo que for disparado consome 1 unidade da quota diária do destino.
5. Sucesso: grava `place_photos` (referência, base64, dimensões, `html_attributions`) e preenche `principal_photo` se estava vazio. A resposta daquela linha leva o base64.
6. Details OK sem foto, ou Details `NOT_FOUND` (inclui `ChIJSpaceAdvCanelaTest01`): grava `photo_checked_at = agora` e devolve a linha sem `photo`. Não retenta até passar `voy.places.google.ttl-days` (30). Timeout, `OVER_QUERY_LIMIT`, `REQUEST_DENIED` e falha de rede **não** gravam `photo_checked_at`.
7. Orçamento: discover reusa o restante de `voy.places.fallback.timeout-ms` (5000) já usado no fallback. Recomendações abrem o mesmo teto de 5000 ms só para o fill da página. Estouro → 200 com as fotos que já chegaram; o restante pode gravar em fundo no pool de foto já existente, sem atrasar a resposta.
8. `saveIfAbsent`: se o lugar já existe e ainda não tem foto principal gravada, e o incoming traz fotos de lista, persiste essas fotos e preenche `principal_photo` vazio. Não cria linha nova. Não altera o JSON da busca (#92).
9. Foto Google já gravada continua sendo servida depois de `google_expires_at` (stale-while-revalidate da #67). Este plano não acrescenta refresh de foto no `GoogleRevalidationJob`.

## Impact

**Muda**

- Página de recomendações e de discover passa a devolver `photo` quando a foto principal puder ser obtida e gravada.
- Discover aplica o fill a toda linha da página atual sem banner, ainda depois de ordenar e paginar.
- `saveIfAbsent` deixa de descartar foto de lista quando o seed (ou outra linha) já existe sem foto.
- Details sem download de galeria passa a expor a primeira `photo_reference`.
- V47 adiciona `place.photo_checked_at`. V1–V46 intactas.

**Não muda**

- Shape de `PlaceResponse`: `photo` continua base64 cru, sem data-uri e sem chave. Sem URL de foto (#92).
- `POST /v1/places/search`: skip do Google, cache e tamanho da resposta ficam na #92.
- `GET /v1/places/{placeId}` e `GetPlaceDetailsService` (#84).
- Nearby V1, recommendations seed flag, raio da #93, paginação, exclusões duras, TTL 30 dias, quota 150/dia de Gramado/Canela, jobs, app mobile.
- Seed V21/V22: nenhuma migration aplicada é editada. O id de teste da #96 permanece; o fill só deixa essa linha sem foto.
- Teto 150000 bytes / 200000 caracteres e `LIST_PHOTO_MAX_WIDTH = 400`.

**Overlap e ordem**

- #92 mexe em search, persistência de foto na busca e formato base64 vs URL. Esta branch não edita `SearchPlacesService` nem troca `photo` por URL. O único ponto compartilhado é `saveIfAbsent` gravar foto em linha já existente; se a #92 entrar antes em `develop`, o implementador rebaseia e mantém o heal de linha existente.
- #84 mexe em detalhe local vs Google. Esta branch não edita `GetPlaceDetailsService` nem o path `{placeId}`.
- #96 não apaga o seed de teste. Fill com Google 404 nessa linha não pode 500.
- #81: base própria vazia em produção. Fill não inventa foto OSM; só enriquece quem já tem `google_place_id` ou referência.
- #93 (raio das recomendações) fica de fora.

## Relations

| Peça | Reuso vs criação |
| --- | --- |
| `Place.principalPhotos` / `principalPhotoBase64` / tetos 150000 e 200000 | **Reuso** |
| `PlaceResponse.bannerPhoto` | **Reuso** — continua base64 |
| `RelationalPlaceRepository.toListWithPrincipalPhoto` / `savePlacePhoto` / `findAllPlacePhotoById` | **Reuso** |
| `GooglePlacesPort.fetchListPhoto` / `GooglePlacesAdapter.fetchListPhoto` / mock | **Reuso** |
| `GooglePlacesPort.getPlaceDetailsWithoutPhotos` | **Editar** — incluir a primeira `photo_reference` sem baixar bytes |
| `PlaceDetails` | **Editar** — campo da referência principal, sem galeria |
| `GoogleFallbackService.attachPhotos` | **Editar** — delegar o fill; manter pool, timeout e persistência já existentes |
| `DiscoverPlacesService` | **Editar** — fill da página atual para qualquer linha sem banner, não só `lastResort` |
| `GetRecommendedPlacesService` | **Editar** — fill da página atual depois de paginar |
| `PlacePersistService.saveIfAbsent` | **Editar** — heal de foto em linha existente sem banner |
| `DestinationResolver` / `DestinationQuotaPort` / `DestinationQuotaCalculator` | **Reuso** |
| `PlacesApiClient.LIST_PHOTO_MAX_WIDTH` | **Reuso** |
| `ListPhotoFillService` | **Criar** em `domain/service` — um fill compartilhado; evita inflar `GoogleFallbackService` (487 linhas) |
| `SearchPlacesService` | **Não editar** |
| `GetPlaceDetailsService` / `PlaceController` detalhe | **Não editar** |
| Flyway V47 | **Criar** `V47__place_photo_checked_at.sql` |
| Job novo de backfill | **Não criar** |

Busca de reuso: o download de lista, o teto, a leitura do banner e a quota por destino já existem. Falta um fill de página para linhas que não são último recurso, e o heal do seed no `saveIfAbsent`.

## Surface

Contexto: `/api/registration`.

| Método/path | Mudança |
| --- | --- |
| `GET /v1/places/recommendations` | Contrato igual. `places[].photo` passa a vir preenchido quando a foto principal puder ser gravada. 200 / 404 / 400 como hoje. |
| `GET /v1/places/discover` | Contrato igual. Mesma regra de `photo` na página atual. 200 / 204 / 400 / 422 como hoje. |
| `POST /v1/places/search` | Nenhum. |
| `GET /v1/places/{placeId}` | Nenhum. |
| `GET /v1/places` | Nenhum contrato. Nearby V1 só se beneficia se `saveIfAbsent` passar a gravar foto em linha já existente. |

`photo` continua base64 cru. `photoReference` continua a referência Google quando houver. Sem chave i18n nova: falha de foto não vira erro HTTP.

OpenAPI dos dois GETs não ganha campo novo.

## Landing

Só o que a implementação cria ou edita. Sem código de produção neste passo.

**domain**

- `service/ListPhotoFillService.java` — **criar**. Fill da página, quota, orçamento, persistência, `photo_checked_at`.
- `service/GetRecommendedPlacesService.java` — chamar o fill depois de paginar.
- `service/DiscoverPlacesService.java` — fill de toda a página atual sem banner; manter o recorte “só a página atual”.
- `service/GoogleFallbackService.java` — `attachPhotos` delega ao fill; não crescer a classe com regra nova de seed.
- `service/PlacePersistService.java` — `saveIfAbsent` grava foto de lista em linha existente sem banner.
- `entity/Place.java` — `photoCheckedAt` se o domínio precisar ler o carimbo.
- `entity/PlaceDetails.java` — referência da foto principal, sem lista de bytes.
- `ports/GooglePlacesPort.java` — só se a assinatura de Details sem fotos precisar deixar a referência explícita; preferir o campo em `PlaceDetails`.

**application**

- Nenhum controller novo. `PlaceController` permanece; o fill fica no serviço.

**infrastructure**

- `agents/adapters/GooglePlacesAdapter.java` (+ mock) — Details sem fotos copia a primeira `photo_reference` e **não** chama `getPlacePhotos`.
- `model/PlaceModel.java` — mapear `photo_checked_at`.
- `db/migration/V47__place_photo_checked_at.sql` — `ALTER TABLE registration.place ADD COLUMN photo_checked_at TIMESTAMP`. Sem backfill de bytes. Sem editar V1–V46. Sem segredo.

**docs**

- `docs/changes/YYYY-MM-DD-missing-list-photos.md` — some na implementação (`.cursor/rules/documentation.mdc`).

**testes** (Postgres real + Flyway, `PostgresItSupport` / `NearbyV2PostgresSupport` / `IT_DATASOURCE_*`; H2, repositório em memória e Mockito sozinhos **não** fecham os critérios)

- `MissingListPhotosHttpPostgresTest` — recomendações: seed sem foto + mock de Details/Photo → 200 com `photo`; segundo GET não chama Google; Details 404 → 200 sem `photo`; quota esgotada → 200 sem fill; timeout → 200.
- `MissingListPhotosDiscoverHttpPostgresTest` — discover: linha da base/seed sem foto na página atual recebe fill; linha fora da página não dispara Photo; página 2 só busca as fotos dela; último recurso continua com foto; orçamento da página permanece.
- `PlacePersistServicePhotoHealPostgresTest` — `saveIfAbsent` em `google_place_id` já existente sem foto grava `place_photos` e preenche `principal_photo` vazio; linha que já tem banner não duplica (`V42` único `(place_id, photo_reference)`).
- `V47PhotoCheckedAtMigrationTest` — V47 aplica sobre V46; coluna existe; V1–V46 checksum intacto.
- `GooglePlacesAdapterTest` — Details sem fotos devolve a referência e não baixa galeria.
- `ListPhotoFillServiceTest` — unidade com portas mockadas: banner presente não chama Google; sem `google_place_id` não chama Google; falha não lança.
- `NearbyV2FallbackHttpPostgresTest` continua verde (orçamento de foto da página).
- `ArchitectureFitnessTest` verde.
- `./mvnw clean verify` verde.

**fora do Landing**

- `SearchPlacesService`, troca de base64 por URL, cache de busca (#92)
- `GetPlaceDetailsService` e lookup por id interno (#84)
- Edição de V1–V46, seed V21/V22, delete do lugar de teste (#96)
- Job novo, refresh mensal de foto, PostGIS, app mobile
- Comentário ou javadoc que explique comportamento
- Arquivo com mais de 1000 linhas
- Segredo em código ou migration

## Criteria

1. `GET /v1/places/recommendations` em coordenada de Gramado, com os 11 patrocinados do seed sem foto gravada e Google mockado devolvendo referência + bytes de lista, responde **200** e cada item elegível traz `photo` base64 não vazio.
2. O mesmo fill vale para `GET /v1/places/discover`: linha da página atual sem banner e com `google_place_id` ou `principal_photo` sai com `photo` quando o Google mockado entrega a foto.
3. Fill só ocorre depois de ordenar e paginar. Linha fora da página atual não dispara `fetchListPhoto`. Página 2 do discover só busca foto das linhas dessa página. O orçamento aceito da #67 permanece.
4. Linha que já tem banner gravado dentro do teto não chama Details nem Photo. Segundo GET idêntico serve o banco.
5. `principal_photo` vazio e `google_place_id` presente: Details sem download de galeria obtém a referência, grava `principal_photo`, baixa só a foto de lista (400 px) e persiste em `place_photos`.
6. Lugar sem `google_place_id` não chama o Google e pode sair sem `photo`. A lista continua 200 (discover) ou 200/404 vazio como hoje.
7. Falha, timeout, quota esgotada, destino ausente ou Google 404 **não** mudam o status da lista. Recomendações e discover seguem 200 com os itens; `photo` pode faltar.
8. Details OK sem foto, ou Details not found, grava `photo_checked_at`. Novo pedido dentro de 30 dias não retenta Google para essa linha. Timeout e erro transitório não gravam o carimbo.
9. Cada Details e cada Photo disparados consomem 1 da quota diária do destino. Quota esgotada pula o fill restante.
10. `saveIfAbsent` em lugar já existente sem foto principal, com incoming trazendo foto de lista, grava a foto e preenche `principal_photo` vazio. Não insere segundo `place`. Não duplica `(place_id, photo_reference)`.
11. V47 aplica sobre V46. V1–V46 não são editadas. `photo_checked_at` existe em `registration.place`.
12. Contrato: `photo` continua base64; search e detalhe não mudam nesta branch. Teto 150000 bytes / 200000 caracteres permanece.
13. Testes dos critérios 1–11 contra Postgres migrado com Flyway. Sem prova só em memória ou só Mockito. `./mvnw clean verify` verde. `ArchitectureFitnessTest` verde.
14. Código de produção novo ou editado sem comentário nem javadoc de comportamento. Nenhum arquivo do Landing passa de 1000 linhas. Sem segredo.

## Decisões acordadas

Marlon pediu execução autônoma. Cada item abaixo lista as opções, a recomendação adotada e o efeito no Criteria.

### A. Quando buscar a foto que falta

1. Job noturno que varre `place` sem foto.
2. Fill no GET da lista, só na página atual, e persistir.
3. Só persistir foto quando nearby/search já tiverem baixado, sem Google no GET.

**Adotado: 2.** O QA lê a lista agora; job depende de `VOY_JOBS_ENABLED` (default off) e do plano free. A opção 3 não cura o seed, porque `saveIfAbsent` hoje ignora linha existente. Criteria 1–4.

### B. Referência vazia no seed

1. `getPlaceDetails` completo, baixando a galeria.
2. Details sem bytes, copiar a primeira `photo_reference`, depois `fetchListPhoto`.
3. Text Search / Nearby pelo nome (descoberta).

**Adotado: 2.** A #67 proíbe o Google descobrir. Galeria completa estoura o teto de lista e pisa na #92. Criteria 5.

### C. Quota

1. Não consumir: foto é enriquecimento.
2. Um consumo por GET que precise de fill.
3. Um consumo por chamada Details ou Photo.

**Adotado: 3.** Photo e Details são chamadas Google cobradas; o teto de Gramado/Canela é 150/dia. Sem destino resolvido, não chama o Google. Criteria 7 e 9.

### D. Orçamento de foto da página (item aceito da #67)

1. Manter fill só em `lastResort`.
2. Estender o mesmo recorte (página atual, depois de paginar, tempo restante) a qualquer linha sem banner.
3. Buscar foto de todas as linhas elegíveis antes de paginar.

**Adotado: 2.** A #67 já aceitou o recorte da página; o QA mostrou linha de banco sem banner fora do último recurso. A opção 3 reabre o custo que a round 9 fechou. Criteria 2–3.

### E. Cache negativo

1. Retentar Google em todo GET quando não há foto.
2. Cache em memória (some no spin-down do Render).
3. V47 `place.photo_checked_at`; retenta só depois do TTL de 30 dias. Carimba sucesso sem foto e not found. Não carimba timeout nem erro transitório.

**Adotado: 3.** Sem migration, o id de teste da #96 e lugar sem foto no Google queimariam quota a cada lista. Criteria 8 e 11.

### F. `saveIfAbsent` em linha já existente

1. Continuar retornando cedo.
2. Se a linha existente não tem banner e o incoming traz foto de lista, gravar a foto e preencher `principal_photo` vazio.
3. Trocar `saveIfAbsent` por upsert completo de nearby/search.

**Adotado: 2.** Cura o seed quando V1/search já baixaram a foto, sem reescrever persistência. A opção 3 invade a #92. Criteria 10.

### G. Formato de `photo` e overlap com a #92

1. Passar listas para URL da foto.
2. Manter base64 e não editar search.
3. Search passa a reusar o fill desta issue.

**Adotado: 2.** A #92 é a dona de refetch, cache e URL. Esta issue só exige foto presente nas duas listas do QA. Criteria 12.

### H. Overlap com a #84

1. Detalhe local também devolve a foto preenchida aqui.
2. Não editar detalhe nesta branch.
3. Fill de lista chama o mesmo serviço de detalhe.

**Adotado: 2.** A #84 corrige 404/422 do detalhe. Criteria 12.

### I. Lugar sem `google_place_id`

1. Text Search pelo nome para achar foto.
2. Deixar sem foto.
3. Placeholder local.

**Adotado: 2.** Sem vínculo Google, buscar foto seria descoberta. Criteria 6.

### J. Falha e timeout

1. 503 se qualquer foto falhar.
2. 200 com as fotos que chegaram; fundo pode gravar o resto.
3. Esperar todas as fotos sem teto.

**Adotado: 2.** Igual ao fallback da #67. Render free e teto de 5 s. Criteria 7.

### K. Tamanho e TTL da foto gravada

1. Gravar galeria 800 px.
2. Foto de lista 400 px, teto 150000 bytes, servir stale, sem refresh mensal nesta issue.
3. Não persistir bytes; baixar a cada GET.

**Adotado: 2.** Reusa o teto de 14/11 e o stale-while-revalidate da #67. A opção 3 é o sintoma da #92. Criteria 4 e 12.

## Fora de escopo

- Implementar neste passo; `/speckit.tasks`; `/speckit.implement`.
- #92 (search refetch, cache, URL vs base64) e #84 (detalhe local).
- #93 raio das recomendações; #96 remoção do seed de teste; #81 ingestão OSM.
- Trocar base64 por URL; job novo; refresh de foto no `GoogleRevalidationJob`.
- Editar V1–V46. Pull request, merge, comentário em issue.

## Próximo passo

`/speckit.verify` usa `specs/98-missing-photos/checks.md`. Implementação numa sessão seguinte, com Postgres + Flyway e `./mvnw clean verify`. Sem pull request neste passo.
