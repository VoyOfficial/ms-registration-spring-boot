# Checks — Lugares sem foto nas recomendações e no discover

## Coverage

Um item por critério do plano. Nada do Criteria fica sem check. Nada entra aqui sem estar no Criteria.

- [ ] C1: `GET /v1/places/recommendations` em coordenada de Gramado, com `pageSize` ≥ 11, os 11 patrocinados do seed sem foto gravada e Google mockado devolvendo referência + bytes de lista, responde **200** e cada item elegível (id Google real) traz `photo` base64 não vazio. `ChIJSpaceAdvCanelaTest01` pode sair sem `photo`.
  - Prova: `./mvnw test -Dtest=MissingListPhotosHttpPostgresTest#recommendationsFillMissingSeedPhotos` (Postgres + Flyway; `pageSize=20`; ids reais com `photo` base64; id de teste sem exigir `photo`). `RecommendedPlacesIntegrationTest` é H2 e não fecha C1.

- [ ] C2: O mesmo fill vale para `GET /v1/places/discover`: linha da página atual sem banner e com `google_place_id` ou `principal_photo` sai com `photo` quando o Google mockado entrega a foto.
  - Prova: `./mvnw test -Dtest=MissingListPhotosDiscoverHttpPostgresTest#discoverFillsCurrentPageRowsMissingBanner`

- [ ] C3: Fill só ocorre depois de ordenar e paginar. Linha fora da página atual não dispara `fetchListPhoto`. Página 2 de recomendações (default `pageSize=5`) e do discover só busca foto das linhas dessa página. O orçamento aceito da #67 permanece.
  - Prova: `./mvnw test -Dtest=MissingListPhotosHttpPostgresTest#recommendationsPageTwoFetchesOnlyItsPhotos,MissingListPhotosDiscoverHttpPostgresTest#photoFillFollowsCurrentPageOnly,NearbyV2FallbackHttpPostgresTest#firstPagePhotoBudgetFollowsPageOrder,NearbyV2FallbackHttpPostgresTest#secondPageFetchesOnlyItsLastResortPhotos`

- [ ] C4: Linha que já tem banner gravado dentro do teto não chama Details nem Photo. Segundo GET idêntico de recomendações e de discover serve o banco.
  - Prova: `./mvnw test -Dtest=MissingListPhotosHttpPostgresTest#secondRecommendationsGetServesStoredPhotoWithoutGoogle,MissingListPhotosDiscoverHttpPostgresTest#secondDiscoverGetServesStoredPhotoWithoutGoogle`

- [ ] C5: `principal_photo` vazio e `google_place_id` presente: Details sem download de galeria obtém a referência, grava `principal_photo`, baixa só a foto de lista (400 px) e persiste em `place_photos`. O mock de Details também expõe a referência, sem galeria.
  - Prova: `./mvnw test -Dtest=GooglePlacesAdapterTest,GooglePlacesAdapterMockTest,MissingListPhotosHttpPostgresTest#blankPrincipalPhotoUsesDetailsReferenceThenListPhoto`

- [ ] C6: Lugar sem `google_place_id` não chama o Google e pode sair sem `photo`. A lista continua 200 (discover) ou 200/404 vazio como hoje.
  - Prova: `./mvnw test -Dtest=MissingListPhotosDiscoverHttpPostgresTest#ownBaseRowWithoutGoogleIdStaysOkWithoutPhoto`. `ListPhotoFillServiceTest#placeWithoutGoogleIdSkipsGoogle` é unidade e não fecha C6 sozinho.

- [ ] C7: Falha, timeout, quota esgotada, destino ausente ou Google 404 **não** mudam o status da lista. O fill captura `PlaceDetailsNotFoundApiClientException` e as falhas transitórias; o advice não transforma a lista em 404/429. Recomendações e discover seguem 200 com os itens; `photo` pode faltar.
  - Prova: `./mvnw test -Dtest=MissingListPhotosHttpPostgresTest#photoFillFailureKeepsRecommendationsOk,MissingListPhotosHttpPostgresTest#detailsNotFoundKeepsRecommendationsOk,MissingListPhotosHttpPostgresTest#missingDestinationKeepsRecommendationsOk,MissingListPhotosDiscoverHttpPostgresTest#photoFillFailureKeepsDiscoverOk,NearbyV2FallbackHttpPostgresTest#failedPhotoFetchKeepsDiscoverOk`

- [ ] C8: Details OK sem foto, Details not found, ou Photo permanente sem bytes, grava `photo_checked_at`. Novo pedido dentro de 30 dias não retenta Google para essa linha. Timeout e erro transitório não gravam o carimbo. Vale para recomendações e discover.
  - Prova: `./mvnw test -Dtest=MissingListPhotosHttpPostgresTest#notFoundAndEmptyPhotoStampCheckedAtAndSkipRetry,MissingListPhotosHttpPostgresTest#detailsWithoutPhotoReferenceStampCheckedAtAndSkipRetry,MissingListPhotosHttpPostgresTest#photoWithoutBytesStampsCheckedAtAndSkipRetry,MissingListPhotosHttpPostgresTest#timeoutDoesNotStampPhotoCheckedAt,MissingListPhotosHttpPostgresTest#transientPhotoFailureDoesNotStampAndRetries,MissingListPhotosDiscoverHttpPostgresTest#discoverNotFoundStampsCheckedAtAndSkipRetry,MissingListPhotosDiscoverHttpPostgresTest#discoverDetailsWithoutPhotoReferenceStampCheckedAtAndSkipRetry,MissingListPhotosDiscoverHttpPostgresTest#discoverPhotoWithoutBytesStampsCheckedAtAndSkipRetry,MissingListPhotosDiscoverHttpPostgresTest#discoverTimeoutDoesNotStampPhotoCheckedAt,MissingListPhotosDiscoverHttpPostgresTest#discoverTransientPhotoFailureDoesNotStampAndRetries,GooglePlacesAdapterTest#fetchListPhotoPropagatesClientFailure,PlacesApiClientPhotoDownloadTest#fetchListPhotoThrowsWhenDownloadFails`

- [ ] C9: Cada Details e cada Photo do fill **novo** (recomendações e linha local/seed do discover) consomem 1 da quota diária do destino. Quota esgotada pula o fill restante. Photo de último recurso da #67 não ganha consumo extra.
  - Prova: `./mvnw test -Dtest=MissingListPhotosHttpPostgresTest#eachGooglePhotoCallConsumesDestinationQuota,MissingListPhotosHttpPostgresTest#exhaustedQuotaKeepsRecommendationsOkAndSkipsFill,MissingListPhotosDiscoverHttpPostgresTest#exhaustedQuotaSkipsPhotoFill,MissingListPhotosDiscoverHttpPostgresTest#lastResortPhotoDoesNotConsumeExtraQuota`

- [ ] C10: `saveIfAbsent` em lugar já existente sem foto principal, com incoming trazendo foto de lista, grava a foto e preenche `principal_photo` vazio. Hidrata fotos da linha existente. Não insere segundo `place`. Não duplica `(place_id, photo_reference)`. Incoming sem bytes não grava foto.
  - Prova: `./mvnw test -Dtest=PlacePersistServicePhotoHealPostgresTest`

- [ ] C11: A migration nova (V47 ou próxima livre V47+) aplica sobre V46. V1–V46 não são editadas. `photo_checked_at` existe em `registration.place`.
  - Prova: `./mvnw test -Dtest=V47PhotoCheckedAtMigrationTest && git diff --name-only origin/develop...HEAD -- src/main/resources/db/migration` sem `V1`–`V46`; o arquivo novo é `V47__place_photo_checked_at.sql` ou a próxima livre `V4[7-9]__` / `V[5-9][0-9]__`

- [ ] C12: Contrato: `photo` continua base64; search e detalhe não mudam nesta branch. Teto 150000 bytes / 200000 caracteres permanece. `SearchPlacesService` permanece fora do diff.
  - Prova: `git diff --name-only origin/develop...HEAD` sem `SearchPlacesService.java` e sem `GetPlaceDetailsService.java`; `./mvnw test -Dtest=PlacePrincipalPhotosTest,PlaceResponseTest`

- [ ] C13: Testes dos critérios 1–11 contra Postgres migrado com Flyway. Sem prova só em memória ou só Mockito. H2 de `RecommendedPlacesIntegrationTest` não fecha C1. `./mvnw clean verify` verde. `ArchitectureFitnessTest` verde.
  - Prova: `./mvnw test -Dtest=ArchitectureFitnessTest && ./mvnw clean verify` com `IT_DATASOURCE_*`

- [ ] C14: Código de produção novo ou editado sem comentário nem javadoc de comportamento. Nenhum arquivo do Landing passa de 1000 linhas. Sem segredo.
  - Prova: inspeção dos arquivos do Landing; `wc -l` em cada arquivo Java/SQL tocado ≤ 1000

## Lean-checks do plano

- Criteria 1–14 têm C1–C14.
- Decisões A–K estão fechadas no Problem, Flow, Impact, Landing, Criteria e em Decisões acordadas.
- Overlap #92: esta branch não edita `SearchPlacesService`; heal de `saveIfAbsent` é o único ponto compartilhado; busca continua com attach próprio, skip de referência V42 e timeout sem banner.
- Overlap #84 está no Impact, Surface, Landing e C12.
- Orçamento de foto da página da #67 está em C3. Photo de último recurso não ganha quota extra (C9).
- Details 404 do seed de teste não pode virar 404/429 da lista (C7).
- Default `pageSize=5` das recomendações está em C1 e C3.
- Landing cita migration V47+, `ListPhotoFillService`, fill de recomendações e discover, heal do `saveIfAbsent`, Details sem galeria, mock com `photo_reference`, `AuthAcceptance` na versão 47 e `GooglePlacesAdapter`/`PlacesApiClient` na Photo de lista.
- Gates: Postgres real + Flyway, `./mvnw clean verify`, sem comentário/javadoc de comportamento, teto de 1000 linhas, sem segredo.

## Handoff

- Plano: specs/98-missing-photos/plan.md
- Landing: `ListPhotoFillService`, `GetRecommendedPlacesService`, `DiscoverPlacesService`, `GoogleFallbackService.attachPhotos`, `PlacePersistService.saveIfAbsent`, `GooglePlacesAdapter` / `GooglePlacesAdapterMock` Details sem galeria, `Place` / `PlaceDetails` / `PlaceModel`, migration `photo_checked_at` V47+, ITs Postgres
- Fora de escopo: #92 search/URL/attach/timeout, #84 detalhe, #93 raio, #96 delete do seed, job novo, edição de V1–V46
- Verificador: `/speckit.verify` numa sessão que não implementou este código
- Implementação: sessão seguinte; esta sessão só fecha o plano e os checks
